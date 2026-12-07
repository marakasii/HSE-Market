package studying.market.payments.payment.services;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "market.payments.inbox.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentInboxWorker {
    private final PaymentProcessor processor;

    public PaymentInboxWorker(PaymentProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${market.payments.inbox.poll-ms:250}")
    public void processPending() {
        for (int i = 0; i < 25; i++) {
            if (!processor.processNext()) {
                return;
            }
        }
    }
}
