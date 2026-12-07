#!/usr/bin/env python3
"""Exercise the running market through its public API and optionally inspect Compose delivery."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
from uuid import uuid4


def eventually(check, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = check()
        if result:
            return result
        time.sleep(0.25)
    raise AssertionError("Timed out waiting for " + check.__name__)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--compose-project", help="enable duplicate delivery checks in this Compose project")
    parser.add_argument("--faults", action="store_true", help="temporarily stop Kafka in that Compose project")
    args = parser.parse_args()
    if args.faults and not args.compose_project:
        parser.error("--faults requires --compose-project")

    def request(method, path, user=None, body=None, expected=200):
        headers = {"Accept": "application/json"}
        data = None
        if user:
            headers["X-User-Id"] = user
        if body is not None:
            data = json.dumps(body).encode()
            headers["Content-Type"] = "application/json"
        req = Request(args.base_url.rstrip("/") + path, data=data, headers=headers, method=method)
        try:
            response = urlopen(req, timeout=8)
        except HTTPError as error:
            response = error
        with response:
            payload = response.read()
            assert response.status == expected, (method, path, expected, response.status, payload)
            return json.loads(payload, parse_float=Decimal) if payload else None

    probe_user = str(uuid4())

    def ready():
        try:
            request("GET", "/api/accounts", probe_user, expected=404)
            return request("GET", "/api/orders", probe_user) == []
        except (URLError, AssertionError, TimeoutError):
            return False

    def account(user):
        return request("POST", "/api/accounts", user, expected=201)

    def balance(user):
        return request("GET", "/api/accounts", user)["balance"]

    def top_up(user, amount):
        return request("POST", "/api/accounts/top-ups", user, {"amount": amount})

    def order(user, amount):
        response = request("POST", "/api/orders", user,
                           {"amount": amount, "description": "Проверка ВышМаркет"}, 202)
        assert response["status"] == "NEW" and response["description"] == "Проверка ВышМаркет", response
        return response["orderId"]

    def current_order(user, order_id):
        return request("GET", "/api/orders/" + order_id, user)

    def terminal_order(user, order_id):
        def finished_processing():
            result = current_order(user, order_id)
            return result if result["status"] != "NEW" else None
        return eventually(finished_processing)

    def compose(*command, input_text=None, override=None):
        project = ["docker", "compose", "-p", args.compose_project]
        if override:
            project += ["-f", "docker-compose.yml", "-f", str(override)]
        return subprocess.run(
            [*project, *command],
            input=input_text, text=True, capture_output=True, check=True, timeout=60,
        ).stdout.strip()

    def sql(service, statement):
        return compose("exec", "-T", service + "-db", "psql", "-U", service,
                       "-d", service, "-At", "-v", "ON_ERROR_STOP=1", "-c", statement)

    def replay(user, order_id, amount):
        topic = "market.order-created.v1"
        event_id = sql("orders", "SELECT event_id FROM outbox_events WHERE "
                                 f"aggregate_id = '{order_id}' AND topic = '{topic}'")
        new_id = str(uuid4())
        payload = json.dumps({"orderId": order_id, "userId": user, "amount": amount})
        lines = "".join(f"event-id:{identifier}\t{order_id}\t{payload}\n"
                        for identifier in (event_id, new_id))
        compose("exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-producer.sh",
                "--bootstrap-server", "kafka:19092", "--topic", topic,
                "--property", "parse.key=true", "--property", "parse.headers=true",
                input_text=lines)

        def duplicate_processed():
            return sql("payments", "SELECT count(*) FROM payment_inbox "
                                   f"WHERE event_id = '{new_id}' AND processed_at IS NOT NULL") == "1"
        eventually(duplicate_processed)
        assert sql("payments", f"SELECT count(*) FROM order_payments WHERE order_id = '{order_id}'") == "1"
        assert sql("payments", "SELECT count(*) FROM outbox_events "
                               f"WHERE aggregate_id = '{order_id}'") == "1"

    eventually(ready)
    user, stranger = (str(uuid4()) for _ in range(2))
    request("GET", "/api/accounts", user, expected=404)
    request("POST", "/api/accounts/top-ups", user, {"amount": 1}, 404)
    request("POST", "/api/accounts", expected=400)
    assert account(user)["balance"] == 0
    request("POST", "/api/accounts", user, expected=409)
    request("POST", "/api/accounts/top-ups", user, {"amount": 0.001}, 400)
    request("POST", "/api/orders", user, {"amount": -1}, 400)
    request("POST", "/api/orders", user, {"amount": 1, "description": "abc\0def"}, 400)
    assert request("GET", "/api/orders", user) == []
    assert top_up(user, 100)["balance"] == 100
    paid = order(user, 35)
    assert terminal_order(user, paid)["status"] == "FINISHED"
    assert balance(user) == 65

    declined = order(user, 66)
    result = terminal_order(user, declined)
    assert (result["status"], result["failureReason"]) == ("CANCELLED", "INSUFFICIENT_FUNDS")
    assert balance(user) == 65
    missing = terminal_order(stranger, order(stranger, 1))
    assert (missing["status"], missing["failureReason"]) == ("CANCELLED", "ACCOUNT_NOT_FOUND")
    assert {item["orderId"] for item in request("GET", "/api/orders", user)} == {paid, declined}
    request("GET", "/api/orders/" + paid, stranger, expected=404)
    print("Account and order APIs, both rejection reasons, validation and user isolation verified.")

    if args.compose_project:
        replay(user, paid, 35)
        assert balance(user) == 65
        top_up(user, 50)
        replay(user, declined, 66)
        assert balance(user) == 115
        assert current_order(user, declined)["status"] == "CANCELLED"
        print("Kafka redelivery with both the original and a new event ID preserved both outcomes.")

    concurrent_user = str(uuid4())
    account(concurrent_user)
    top_up(concurrent_user, 60)
    with ThreadPoolExecutor(max_workers=16) as pool:
        changes = []
        payments = []
        for i in range(16):
            if i < 12:
                payments.append(pool.submit(order, concurrent_user, 5))
            changes.append(pool.submit(top_up, concurrent_user, 2))
        for change in changes:
            change.result()
        for payment in payments:
            assert terminal_order(concurrent_user, payment.result())["status"] == "FINISHED"
    assert balance(concurrent_user) == 32

    scarce_user = str(uuid4())
    account(scarce_user)
    top_up(scarce_user, 20)
    with ThreadPoolExecutor(max_workers=8) as pool:
        order_ids = list(pool.map(lambda _: order(scarce_user, 10), range(8)))
    results = [terminal_order(scarce_user, order_id) for order_id in order_ids]
    assert sum(result["status"] == "FINISHED" for result in results) == 2, results
    assert sum(result["failureReason"] == "INSUFFICIENT_FUNDS" for result in results) == 6, results
    assert balance(scarce_user) == 0
    print("Concurrent top-ups, successful payments and competing debits preserved the balance.")

    if args.faults:
        compose("stop", "kafka")
        try:
            delayed = order(user, 5)
            assert current_order(user, delayed)["status"] == "NEW"
            assert balance(user) == 115
            assert sql("orders", "SELECT count(*) FROM outbox_events "
                                 f"WHERE aggregate_id = '{delayed}' AND published_at IS NULL") == "1"
        finally:
            compose("start", "kafka")
        assert terminal_order(user, delayed)["status"] == "FINISHED"
        assert balance(user) == 110
        print("Order created while Kafka was stopped was paid after Kafka recovered.")

        with TemporaryDirectory() as directory:
            override = Path(directory) / "inbox-only.yml"
            override.write_text(
                "services:\n  payments-service:\n    environment:\n"
                "      MARKET_PAYMENTS_INBOX_ENABLED: 'false'\n", encoding="utf-8",
            )
            compose("up", "-d", "--no-deps", "--force-recreate", "payments-service", override=override)
            try:
                pending = order(user, 7)

                def inbox_durable():
                    return sql("payments", "SELECT count(*) FROM payment_inbox "
                                           f"WHERE order_id = '{pending}' AND processed_at IS NULL") == "1"
                eventually(inbox_durable)
                assert current_order(user, pending)["status"] == "NEW"
                assert balance(user) == 110
            finally:
                compose("up", "-d", "--no-deps", "--force-recreate", "payments-service")
        assert terminal_order(user, pending)["status"] == "FINISHED"
        assert balance(user) == 103
        print("Payment Inbox resumed a durably received order after the Payments container was recreated.")


if __name__ == "__main__":
    main()
