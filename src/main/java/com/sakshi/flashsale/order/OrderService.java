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
public class OrderService {

    private final OrderRepository orderRepository;
    private final InventoryRepository inventoryRepository;
    private final PurchaseAttemptService purchaseAttemptService;

    public OrderService(OrderRepository orderRepository,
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
                .orElseThrow(() -> reject(request, new ResourceNotFoundException(
                        "Flash sale not found with id: " + request.getFlashSaleId())));
        FlashSaleEntity sale = inventory.getFlashSale();

        if (FlashSaleService.statusAt(sale, Instant.now()) != SaleStatus.LIVE) {
            throw reject(request, new ConflictException("Flash sale is not live"));
        }

        long alreadyBought = orderRepository.sumQuantityByFlashSaleIdAndUserId(sale.getId(), request.getUserId());
        if (alreadyBought + request.getQuantity() > sale.getPerUserLimit()) {
            throw reject(request, new ConflictException(
                    "Per-user limit is " + sale.getPerUserLimit() + ", already bought " + alreadyBought));
        }

        if (inventory.getAvailableQuantity() < request.getQuantity()) {
            throw reject(request, new ConflictException("Not enough stock left"));
        }

        // Naive read-modify-write; fixed properly on the zero-oversell day
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - request.getQuantity());

        BigDecimal total = sale.getSalePrice().multiply(BigDecimal.valueOf(request.getQuantity()));
        OrderEntity order = new OrderEntity(null, sale, request.getUserId(), request.getQuantity(),
                sale.getSalePrice(), total, OrderStatus.CONFIRMED);
        OrderEntity savedOrder = orderRepository.save(order);

        purchaseAttemptService.recordSuccess(request);
        return toDTO(savedOrder);
    }

    @Transactional(readOnly = true)
    public OrderDTO getOrderById(Long orderId) {
        OrderEntity order = orderRepository.findWithSaleById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        return toDTO(order);
    }

    // Records the rejection in its own transaction, then hands back the exception to throw
    private RuntimeException reject(PlaceOrderRequest request, RuntimeException exception) {
        purchaseAttemptService.recordRejection(request, exception.getMessage());
        return exception;
    }

    private OrderDTO toDTO(OrderEntity order) {
        return new OrderDTO(order.getId(), order.getFlashSale().getId(),
                order.getFlashSale().getProduct().getName(), order.getUserId(), order.getQuantity(),
                order.getUnitPrice(), order.getTotalAmount(), order.getStatus(), order.getCreatedAt());
    }
}