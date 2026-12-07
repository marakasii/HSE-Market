package studying.market.payments.payment.repository;

import java.sql.Types;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import studying.market.events.OrderCreated;
import studying.market.events.PaymentCompleted;

@Repository
public class OrderPaymentRepository {
    private final JdbcClient jdbc;

    public OrderPaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean claim(OrderCreated event) {
        return jdbc.sql("""
                INSERT INTO order_payments (order_id, user_id, amount)
                VALUES (:orderId, :userId, :amount)
                ON CONFLICT (order_id) DO NOTHING
                """).param("orderId", event.orderId())
                .param("userId", event.userId())
                .param("amount", event.amount()).update() == 1;
    }

    public void complete(PaymentCompleted result) {
        String failure = result.failureReason() == null ? null : result.failureReason().name();
        jdbc.sql("""
                UPDATE order_payments
                SET status = :status, failure_reason = :failure
                WHERE order_id = :orderId
                """).param("orderId", result.orderId())
                .param("status", result.paid() ? "PAID" : "REJECTED")
                .param("failure", failure, Types.VARCHAR).update();
    }
}
