package studying.market.orders.order.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import studying.market.events.PaymentCompleted;
import studying.market.events.PaymentFailure;
import studying.market.messaging.Outbox;
import studying.market.orders.order.enums.OrderStatus;
import studying.market.orders.order.model.MarketOrder;
import studying.market.orders.order.repository.OrdersRepository;

class OrdersServiceTest {
    private final UUID orderId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID eventId = UUID.randomUUID();
    private final OrdersRepository orders = mock(OrdersRepository.class);
    private final OrdersService service = new OrdersService(orders, mock(Outbox.class));

    @Test
    void duplicateKafkaEventDoesNotUpdateTheOrder() {
        service.applyPayment(eventId, new PaymentCompleted(orderId, userId, true, null));

        verify(orders, never()).finish(any(), any());
    }

    @Test
    void sameOutcomeWithAnotherEventIdIsAccepted() {
        var result = new PaymentCompleted(orderId, userId, true, null);
        when(orders.recordPaymentEvent(eventId, orderId)).thenReturn(true);
        when(orders.find(userId, orderId)).thenReturn(Optional.of(finishedOrder()));

        assertDoesNotThrow(() -> service.applyPayment(eventId, result));
        verify(orders).finish(result, OrderStatus.FINISHED);
    }

    @Test
    void contradictoryOutcomeIsRejected() {
        var result = new PaymentCompleted(orderId, userId, false, PaymentFailure.INSUFFICIENT_FUNDS);
        when(orders.recordPaymentEvent(eventId, orderId)).thenReturn(true);
        when(orders.find(userId, orderId)).thenReturn(Optional.of(finishedOrder()));

        assertThrows(IllegalArgumentException.class, () -> service.applyPayment(eventId, result));
        verify(orders).finish(result, OrderStatus.CANCELLED);
    }

    private MarketOrder finishedOrder() {
        return new MarketOrder(orderId, userId, new BigDecimal("25.00"), "",
                OrderStatus.FINISHED, null, Instant.EPOCH);
    }
}
