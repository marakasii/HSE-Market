package studying.market.payments.account.repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import studying.market.payments.account.model.Account;

@Repository
public class AccountRepository {
    private static final RowMapper<Account> ACCOUNT_MAPPER = (row, index) ->
            new Account(row.getObject("user_id", UUID.class), row.getBigDecimal("balance"));

    private final JdbcClient jdbc;

    public AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> open(UUID userId) {
        return jdbc.sql("""
                INSERT INTO accounts (user_id)
                VALUES (:userId)
                ON CONFLICT (user_id) DO NOTHING
                RETURNING user_id, balance
                """).param("userId", userId).query(ACCOUNT_MAPPER).optional();
    }

    public Optional<Account> find(UUID userId) {
        return jdbc.sql("SELECT user_id, balance FROM accounts WHERE user_id = :userId")
                .param("userId", userId).query(ACCOUNT_MAPPER).optional();
    }

    public Optional<Account> lock(UUID userId) {
        return jdbc.sql("SELECT user_id, balance FROM accounts WHERE user_id = :userId FOR UPDATE")
                .param("userId", userId).query(ACCOUNT_MAPPER).optional();
    }

    public Account setBalance(UUID userId, BigDecimal balance) {
        return jdbc.sql("""
                UPDATE accounts SET balance = :balance WHERE user_id = :userId
                RETURNING user_id, balance
                """).param("userId", userId).param("balance", balance).query(ACCOUNT_MAPPER).single();
    }
}
