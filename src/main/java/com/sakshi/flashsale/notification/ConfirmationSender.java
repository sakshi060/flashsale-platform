package com.sakshi.flashsale.notification;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.sakshi.flashsale.order.OrderPlacedEvent;

// Stand-in for a real email provider (SMTP, SES): slow and allowed to fail
@Component
public class ConfirmationSender {

    private static final Logger log = LoggerFactory.getLogger(ConfirmationSender.class);

    private final Duration simulatedDelay;

    public ConfirmationSender(@Value("${notification.simulated-delay:0ms}") Duration simulatedDelay) {
        this.simulatedDelay = simulatedDelay;
    }

    public void send(OrderPlacedEvent event) {
        pause(simulatedDelay);
        log.info("Confirmation sent for order {} to user {}: {} unit(s), total {}",
                event.orderId(), event.userId(), event.quantity(), event.totalAmount());
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();      // keep the interrupt flag so the pool can shut down cleanly
        }
    }
}