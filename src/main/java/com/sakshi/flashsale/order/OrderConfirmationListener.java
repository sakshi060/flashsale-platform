package com.sakshi.flashsale.notification;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.sakshi.flashsale.config.AsyncConfig;
import com.sakshi.flashsale.order.OrderPlacedEvent;

@Component
public class OrderConfirmationListener {

    private final ConfirmationSender confirmationSender;

    public OrderConfirmationListener(ConfirmationSender confirmationSender) {
        this.confirmationSender = confirmationSender;
    }

    // AFTER_COMMIT: a rolled-back order never gets an email. @Async: the buyer's request doesn't wait for it.
    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderPlaced(OrderPlacedEvent event) {
        confirmationSender.send(event);
    }
}