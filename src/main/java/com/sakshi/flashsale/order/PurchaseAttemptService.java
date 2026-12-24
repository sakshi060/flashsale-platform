package com.sakshi.flashsale.order;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseAttemptService {

    private final PurchaseAttemptRepository purchaseAttemptRepository;

    public PurchaseAttemptService(PurchaseAttemptRepository purchaseAttemptRepository) {
        this.purchaseAttemptRepository = purchaseAttemptRepository;
    }

    // Must run inside the caller's transaction: if the order rolls back, this row rolls back too
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSuccess(PlaceOrderRequest request) {
        save(request, AttemptOutcome.SUCCESS, null);
    }

    // Called after the order transaction has finished, so it never holds a second connection.
    // REQUIRES_NEW keeps it independent even if someone calls it inside a transaction.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejection(PlaceOrderRequest request, String reason) {
        save(request, AttemptOutcome.REJECTED, reason);
    }

    private void save(PlaceOrderRequest request, AttemptOutcome outcome, String reason) {
        purchaseAttemptRepository.save(new PurchaseAttemptEntity(null, request.getFlashSaleId(),
                request.getUserId(), request.getQuantity(), outcome, reason, Instant.now()));
    }
}