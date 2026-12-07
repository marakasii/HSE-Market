package studying.market.orders.order.repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import studying.market.events.PaymentCompleted;
import studying.market.events.PaymentFailure;
import studying.market.orders.order.enums.OrderStatus;
import studying.market.orders.order.model.CreateOrderRequest;
import studying.market.orders.order.model.MarketOrder;

@Repository
public class OrdersRepository {
    private static final RowMapper<MarketOrder> ORDER_ROW = (rs, row) -> {
        String failure = rs.getString("failure_reason");
        return new MarketOrder(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getBigDecimal("amount"), rs.getString("description"),
                OrderStatus.valueOf(rs.getString("status")),
                failure == null ? null : PaymentFailure.valueOf(failure),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    };

    private final JdbcClient jdbc;

    public OrdersRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public MarketOrder insert(UUID orderId, UUID userId, CreateOrderRequest request) {
        String description = request.description() == null ? "" : request.description();
        return jdbc.sql("""
                INSERT INTO orders (id, user_id, amount, description)
                VALUES (:id, :userId, :amount, :description)
                RETURNING id, user_id, amount, description, status, failure_reason, created_at
                """)
                .param("id", orderId)
                .param("userId", userId)
                .param("amount", request.amount())
                .param("description", description)
                .query(ORDER_ROW)
                .single();
    }

    public List<MarketOrder> list(UUID userId) {
        return jdbc.sql("""
                SELECT id, user_id, amount, description, status, failure_reason, created_at
                FROM orders
                WHERE user_id = :userId
                ORDER BY created_at DESC, id DESC
                """)
                .param("userId", userId)
                .query(ORDER_ROW)
                .list();
    }

    public Optional<MarketOrder> find(UUID userId, UUID orderId) {
        return jdbc.sql("""
                SELECT id, user_id, amount, description, status, failure_reason, created_at
                FROM orders
                WHERE id = :id AND user_id = :userId
                """)
                .param("id", orderId)
                .param("userId", userId)
                .query(ORDER_ROW)
                .optional();
    }

    public boolean recordPaymentEvent(UUID eventId, UUID orderId) {
        return jdbc.sql("""
                INSERT INTO payment_inbox (event_id, order_id)
                VALUES (:eventId, :orderId)
                ON CONFLICT (event_id) DO NOTHING
                """)
                .param("eventId", eventId)
                .param("orderId", orderId)
                .update() == 1;
    }

    public boolean finish(PaymentCompleted result, OrderStatus status) {
        String failure = result.failureReason() == null ? null : result.failureReason().name();
        return jdbc.sql("""
                UPDATE orders SET status = :status, failure_reason = :failure
                WHERE id = :id AND user_id = :userId AND status = 'NEW'
                """)
                .param("status", status.name())
                .param("failure", failure, Types.VARCHAR)
                .param("id", result.orderId())
                .param("userId", result.userId())
                .update() == 1;
    }
}
