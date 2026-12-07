package studying.market.orders.order.services;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import studying.market.events.MarketTopics;
import studying.market.events.OrderCreated;
import studying.market.events.PaymentCompleted;
import studying.market.messaging.Outbox;
import studying.market.orders.order.enums.OrderStatus;
import studying.market.orders.order.model.CreateOrderRequest;
import studying.market.orders.order.model.MarketOrder;
import studying.market.orders.order.repository.OrdersRepository;

@Service
public class OrdersService {
    private final OrdersRepository orders;
    private final Outbox outbox;

    public OrdersService(OrdersRepository orders, Outbox outbox) {
        this.orders = orders;
        this.outbox = outbox;
    }

    @Transactional
    public MarketOrder create(UUID userId, CreateOrderRequest request) {
        MarketOrder order = orders.insert(UUID.randomUUID(), userId, request);
        outbox.enqueue(MarketTopics.ORDER_CREATED, order.orderId(),
                new OrderCreated(order.orderId(), userId, order.amount()));
        return order;
    }

    public List<MarketOrder> list(UUID userId) {
        return orders.list(userId);
    }

    public Optional<MarketOrder> find(UUID userId, UUID orderId) {
        return orders.find(userId, orderId);
    }

    @Transactional
    public void applyPayment(UUID eventId, PaymentCompleted result) {
        if (!orders.recordPaymentEvent(eventId, result.orderId())) {
            return;
        }

        OrderStatus status = result.paid() ? OrderStatus.FINISHED : OrderStatus.CANCELLED;
        if (orders.finish(result, status)) {
            return;
        }

        MarketOrder current = orders.find(result.userId(), result.orderId())
                .orElseThrow(() -> new IllegalArgumentException("Payment result for an unknown order"));
        if (current.status() != status || current.failureReason() != result.failureReason()) {
            throw new IllegalArgumentException("Payment result conflicts with the finalized order");
        }
    }
}
