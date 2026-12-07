package studying.market.payments.payment.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import studying.market.events.MarketTopics;
import studying.market.events.OrderCreated;
import studying.market.events.PaymentCompleted;
import studying.market.events.PaymentFailure;
import studying.market.messaging.Outbox;
import studying.market.payments.account.repository.AccountRepository;
import studying.market.payments.payment.model.InboxEntry;
import studying.market.payments.payment.repository.OrderPaymentRepository;
import studying.market.payments.payment.repository.PaymentInbox;

@Service
public class PaymentProcessor {
    private final PaymentInbox inbox;
    private final OrderPaymentRepository payments;
    private final AccountRepository accounts;
    private final Outbox outbox;

    public PaymentProcessor(PaymentInbox inbox, OrderPaymentRepository payments,
                            AccountRepository accounts, Outbox outbox) {
        this.inbox = inbox;
        this.payments = payments;
        this.accounts = accounts;
        this.outbox = outbox;
    }

    @Transactional
    public boolean processNext() {
        InboxEntry entry = inbox.lockNext().orElse(null);
        if (entry == null) {
            return false;
        }
        OrderCreated event = entry.event();
        if (payments.claim(event)) {
            PaymentFailure failure = debit(event);
            PaymentCompleted result = new PaymentCompleted(
                    event.orderId(), event.userId(), failure == null, failure);
            payments.complete(result);
            outbox.enqueue(MarketTopics.PAYMENT_COMPLETED, event.orderId(), result);
        }
        inbox.markProcessed(entry.eventId());
        return true;
    }

    private PaymentFailure debit(OrderCreated event) {
        var account = accounts.lock(event.userId()).orElse(null);
        if (account == null) {
            return PaymentFailure.ACCOUNT_NOT_FOUND;
        }
        if (account.balance().compareTo(event.amount()) < 0) {
            return PaymentFailure.INSUFFICIENT_FUNDS;
        }
        accounts.setBalance(event.userId(), account.balance().subtract(event.amount()));
        return null;
    }
}
