package com.sakshi.flashsale.stock;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.sakshi.flashsale.sale.InventoryEntity;
import com.sakshi.flashsale.sale.InventoryRepository;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

// Redis can drift from the database (a crash between reserve and commit, a manual restock).
// Every 30 s the live sales' Redis copies are reset to the database numbers.
@Component
public class StockReconcileJob {

    private final InventoryRepository inventoryRepository;
    private final StockGate stockGate;

    public StockReconcileJob(InventoryRepository inventoryRepository, StockGate stockGate) {
        this.inventoryRepository = inventoryRepository;
        this.stockGate = stockGate;
    }

    @Scheduled(fixedDelayString = "${stock-gate.reconcile-interval-ms:30000}")
    @SchedulerLock(name = "reconcileStockGate", lockAtMostFor = "PT1M")
    public void reconcile() {
        for (InventoryEntity inventory : inventoryRepository.findLive(Instant.now())) {
            stockGate.refresh(inventory.getFlashSale().getId(), inventory.getAvailableQuantity());
        }
    }
}