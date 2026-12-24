package com.sakshi.flashsale.order;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;

@Service
public class OrderService {

    private final OrderPlacementService orderPlacementService;
    private final PurchaseAttemptService purchaseAttemptService;
    private final OrderRepository orderRepository;

    public OrderService(OrderPlacementService orderPlacementService,
                        PurchaseAttemptService purchaseAttemptService,
                        OrderRepository orderRepository) {
        this.orderPlacementService = orderPlacementService;
        this.purchaseAttemptService = purchaseAttemptService;
        this.orderRepository = orderRepository;
    }

    // Deliberately NOT @Transactional: the order transaction must finish and return its
    // connection to the pool before the rejection is recorded
    public OrderDTO placeOrder(PlaceOrderRequest request) {
        try {
            return orderPlacementService.placeOrder(request);
        } catch (ConflictException | ResourceNotFoundException exception) {
            purchaseAttemptService.recordRejection(request, exception.getMessage());
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public OrderDTO getOrderById(Long orderId) {
        OrderEntity order = orderRepository.findWithSaleById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        return OrderDTO.from(order);
    }
}