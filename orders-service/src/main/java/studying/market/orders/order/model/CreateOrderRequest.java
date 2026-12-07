package studying.market.orders.order.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateOrderRequest(
        @NotNull @Positive @DecimalMax("99999999999999999.99") @Digits(integer = 17, fraction = 2)
        BigDecimal amount,
        @Size(max = 500) @Pattern(regexp = "[^\\x00]*", message = "must not contain U+0000") String description) {
}
