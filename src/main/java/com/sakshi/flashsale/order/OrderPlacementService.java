package com.sakshi.flashsale.order;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import com.sakshi.flashsale.sale.FlashSaleEntity;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.sale.InventoryEntity;
import com.sakshi.flashsale.sale.InventoryRepository;
import com.sakshi.flashsale.sale.SaleStatus;

@Service
public class OrderPlacementService {

    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final PurchaseAttemptService purchaseAttemptService;

    public OrderPlacementService(OrderRepository orderRepository,
                                 InventoryRepository inventoryRepository,
                                 PurchaseAttemptService purchaseAttemptService) {
        this.orderRepository = orderRepository;
        this.inventoryRepository = inventoryRepository;
        this.purchaseAttemptService = purchaseAttemptService;
    }

    // One transaction: stock decrement, order row and success record commit or roll back together
    @Transactional
    public OrderDTO placeOrder(PlaceOrderRequest request) {
        InventoryEntity inventory = inventoryRepository.findByFlashSaleId(request.getFlashSaleId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Flash sale not found with id: " + request.getFlashSaleId()));
        FlashSaleEntity sale = inventory.getFlashSale();

        if (FlashSaleService.statusAt(sale, Instant.now()) != SaleStatus.LIVE) {
            throw new ConflictException("Flash sale is not live");
        }

        // Atomic check-and-decrement in the database; also locks this inventory row until commit
        int updatedRows = inventoryRepository.decrementStock(sale.getId(), request.getQuantity());
        if (updatedRows == 0) {
            throw new ConflictException("Not enough stock left");
        }

        // Checked after taking the row lock, so parallel requests from one user can't both pass.
        // If it fails, the rollback also puts the stock back.
        long alreadyBought = orderRepository.sumQuantityByFlashSaleIdAndUserId(sale.getId(), request.getUserId());
        if (alreadyBought + request.getQuantity() > sale.getPerUserLimit()) {
            throw new ConflictException(
                    "Per-user limit is " + sale.getPerUserLimit() + ", already bought " + alreadyBought);
        }

        BigDecimal total = sale.getSalePrice().multiply(BigDecimal.valueOf(request.getQuantity()));
        OrderEntity order = new OrderEntity(null, sale, request.getUserId(), request.getQuantity(),
                sale.getSalePrice(), total, OrderStatus.CONFIRMED);
        OrderEntity savedOrder = orderRepository.save(order);

        purchaseAttemptService.recordSuccess(request);
        return OrderDTO.from(savedOrder);
    }
}