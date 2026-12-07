package studying.market.orders.order.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import studying.market.events.PaymentFailure;
import studying.market.orders.order.enums.OrderStatus;

public record MarketOrder(
        UUID orderId,
        UUID userId,
        BigDecimal amount,
        String description,
        OrderStatus status,
        PaymentFailure failureReason,
        Instant createdAt) {
}
