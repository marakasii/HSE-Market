package studying.market.payments.payment.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import studying.market.events.OrderCreated;
import studying.market.payments.payment.model.InboxEntry;

@Repository
public class PaymentInbox {
    private final JdbcClient jdbc;

    public PaymentInbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void receive(UUID eventId, OrderCreated event) {
        jdbc.sql("""
                INSERT INTO payment_inbox (event_id, order_id, user_id, amount)
                VALUES (:eventId, :orderId, :userId, :amount)
                ON CONFLICT (event_id) DO NOTHING
                """).param("eventId", eventId)
                .param("orderId", event.orderId())
                .param("userId", event.userId())
                .param("amount", event.amount()).update();
    }

    public Optional<InboxEntry> lockNext() {
        return jdbc.sql("""
                SELECT event_id, order_id, user_id, amount
                FROM payment_inbox
                WHERE processed_at IS NULL
                ORDER BY received_at, event_id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """).query((row, index) -> new InboxEntry(
                        row.getObject("event_id", UUID.class),
                        new OrderCreated(row.getObject("order_id", UUID.class),
                                row.getObject("user_id", UUID.class), row.getBigDecimal("amount"))))
                .optional();
    }

    public void markProcessed(UUID eventId) {
        jdbc.sql("UPDATE payment_inbox SET processed_at = now() WHERE event_id = :eventId")
                .param("eventId", eventId).update();
    }
}
