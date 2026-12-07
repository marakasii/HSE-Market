package studying.market.messaging;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

public class Outbox {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    Outbox(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String topic, UUID aggregateId, Object payload) {
        jdbc.update("""
                INSERT INTO outbox_events (event_id, aggregate_id, topic, payload)
                VALUES (?, ?, ?, ?::jsonb)
                """, UUID.randomUUID(), aggregateId, topic, json.writeValueAsString(payload));
    }
}
