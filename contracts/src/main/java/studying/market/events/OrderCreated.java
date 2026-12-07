package studying.market.events;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public record OrderCreated(UUID orderId, UUID userId, BigDecimal amount) {
    public OrderCreated {
        Objects.requireNonNull(orderId, "orderId is required");
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(amount, "amount is required");
        if (amount.signum() <= 0 || amount.scale() > 2 || (long) amount.precision() - amount.scale() > 17) {
            throw new IllegalArgumentException("Invalid order amount");
        }
    }
}
