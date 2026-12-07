package studying.market.payments.payment.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import studying.market.events.MarketTopics;
import studying.market.events.OrderCreated;
import studying.market.payments.payment.repository.PaymentInbox;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OrderCreatedListener {
    private final JsonMapper json;
    private final PaymentInbox inbox;

    public OrderCreatedListener(JsonMapper json, PaymentInbox inbox) {
        this.json = json;
        this.inbox = inbox;
    }

    @KafkaListener(topics = MarketTopics.ORDER_CREATED, groupId = "market-payments")
    public void receive(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        var header = record.headers().lastHeader("event-id");
        if (header == null || header.value() == null || record.value() == null) {
            throw new IllegalArgumentException("OrderCreated requires an event ID and a payload");
        }
        UUID eventId = UUID.fromString(new String(header.value(), StandardCharsets.UTF_8));
        OrderCreated event = json.readValue(record.value(), OrderCreated.class);
        if (event == null || !event.orderId().toString().equals(record.key())) {
            throw new IllegalArgumentException("OrderCreated key must match orderId");
        }
        inbox.receive(eventId, event);
        acknowledgment.acknowledge();
    }
}
