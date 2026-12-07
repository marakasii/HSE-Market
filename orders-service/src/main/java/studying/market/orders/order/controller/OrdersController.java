package studying.market.orders.order.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import studying.market.orders.order.model.CreateOrderRequest;
import studying.market.orders.order.model.MarketOrder;
import studying.market.orders.order.services.OrdersService;

@RestController
@RequestMapping("/api/orders")
public class OrdersController {
    private final OrdersService orders;

    public OrdersController(OrdersService orders) {
        this.orders = orders;
    }

    @PostMapping
    public ResponseEntity<MarketOrder> create(@RequestHeader("X-User-Id") UUID userId,
            @Valid @RequestBody CreateOrderRequest request) {
        MarketOrder order = orders.create(userId, request);
        return ResponseEntity.accepted()
                .location(URI.create("/api/orders/" + order.orderId()))
                .body(order);
    }

    @GetMapping
    public List<MarketOrder> list(@RequestHeader("X-User-Id") UUID userId) {
        return orders.list(userId);
    }

    @GetMapping("/{orderId}")
    public MarketOrder get(@RequestHeader("X-User-Id") UUID userId, @PathVariable UUID orderId) {
        return orders.find(userId, orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }
}
