package studying.market.payments.account.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import studying.market.payments.account.model.Account;
import studying.market.payments.account.model.TopUpRequest;
import studying.market.payments.account.services.AccountService;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {
    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Account create(@RequestHeader("X-User-Id") UUID userId) {
        return accounts.create(userId);
    }

    @PostMapping("/top-ups")
    public Account topUp(@RequestHeader("X-User-Id") UUID userId,
                         @Valid @RequestBody TopUpRequest request) {
        return accounts.topUp(userId, request.amount());
    }

    @GetMapping
    public Account get(@RequestHeader("X-User-Id") UUID userId) {
        return accounts.get(userId);
    }
}
