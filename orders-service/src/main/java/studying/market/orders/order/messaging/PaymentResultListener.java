package studying.market.orders.order.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import studying.market.events.MarketTopics;
import studying.market.events.PaymentCompleted;
import studying.market.orders.order.services.OrdersService;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentResultListener {
    private final JsonMapper json;
    private final OrdersService orders;

    public PaymentResultListener(JsonMapper json, OrdersService orders) {
        this.json = json;
        this.orders = orders;
    }

    @KafkaListener(topics = MarketTopics.PAYMENT_COMPLETED, groupId = "market-orders")
    public void receive(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        Header eventId = record.headers().lastHeader("event-id");
        if (eventId == null || eventId.value() == null || record.value() == null) {
            throw new IllegalArgumentException("Payment result must have an event-id and a body");
        }
        PaymentCompleted result = json.readValue(record.value(), PaymentCompleted.class);
        if (result == null || !result.orderId().toString().equals(record.key())) {
            throw new IllegalArgumentException("Payment result key must match orderId");
        }
        orders.applyPayment(UUID.fromString(new String(eventId.value(), StandardCharsets.UTF_8)), result);
        acknowledgment.acknowledge();
    }
}
