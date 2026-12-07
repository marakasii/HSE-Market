package studying.market.payments.account.services;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import studying.market.payments.account.model.Account;
import studying.market.payments.account.repository.AccountRepository;

@Service
public class AccountService {
    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public Account create(UUID userId) {
        return accounts.open(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.CONFLICT, "Account already exists"));
    }

    public Account get(UUID userId) {
        return accounts.find(userId).orElseThrow(AccountService::accountMissing);
    }

    @Transactional
    public Account topUp(UUID userId, BigDecimal amount) {
        Account account = accounts.lock(userId).orElseThrow(AccountService::accountMissing);
        BigDecimal balance = account.balance().add(amount);
        if (balance.compareTo(MAX_BALANCE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Account balance would exceed the supported limit");
        }
        return accounts.setBalance(userId, balance);
    }

    private static ResponseStatusException accountMissing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account does not exist");
    }
}
