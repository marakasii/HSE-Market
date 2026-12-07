package studying.market.messaging;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

public class OutboxPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int BATCH_SIZE = 20;
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;

    OutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka,
                    PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${market.outbox.poll-ms:250}")
    public void publish() {
        for (int i = 0; i < BATCH_SIZE && !Thread.currentThread().isInterrupted(); i++) {
            if (!Boolean.TRUE.equals(transaction.execute(status -> publishNext()))) {
                return;
            }
        }
    }

    private boolean publishNext() {
        var pending = jdbc.query("""
                SELECT event_id, aggregate_id, topic, payload::text
                FROM outbox_events
                WHERE published_at IS NULL AND available_at <= clock_timestamp()
                ORDER BY available_at, event_id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, (row, number) -> new OutboxEvent(row.getObject(1, UUID.class),
                row.getObject(2, UUID.class), row.getString(3), row.getString(4)));
        if (pending.isEmpty()) {
            return false;
        }
        var event = pending.getFirst();
        var record = new ProducerRecord<>(event.topic(), event.aggregateId().toString(), event.payload());
        record.headers().add("event-id", event.id().toString().getBytes(StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            jdbc.update("""
                    UPDATE outbox_events
                    SET available_at = clock_timestamp() + INTERVAL '2 seconds'
                    WHERE event_id = ?
                    """, event.id());
            LOG.warn("Kafka publish failed for outbox event {} on {}: {}",
                    event.id(), event.topic(), exception.toString());
            return false;
        }
        jdbc.update("UPDATE outbox_events SET published_at = clock_timestamp() WHERE event_id = ?", event.id());
        return true;
    }

    private record OutboxEvent(UUID id, UUID aggregateId, String topic, String payload) {
    }
}
