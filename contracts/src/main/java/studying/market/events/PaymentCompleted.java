package studying.market.events;

import java.util.Objects;
import java.util.UUID;

public record PaymentCompleted(UUID orderId, UUID userId, Boolean paid, PaymentFailure failureReason) {
    public PaymentCompleted {
        Objects.requireNonNull(orderId, "orderId is required");
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(paid, "paid is required");
        if (paid == (failureReason != null)) {
            throw new IllegalArgumentException("Failure reason must be present only when payment failed");
        }
    }
}
