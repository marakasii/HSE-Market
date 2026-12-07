package studying.market.payments.payment.model;

import java.util.UUID;
import studying.market.events.OrderCreated;

public record InboxEntry(UUID eventId, OrderCreated event) {
}
