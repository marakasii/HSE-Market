package studying.market.payments.account.model;

import java.math.BigDecimal;
import java.util.UUID;

public record Account(UUID userId, BigDecimal balance) {
}
