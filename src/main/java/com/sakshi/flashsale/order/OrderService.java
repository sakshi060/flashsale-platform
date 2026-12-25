package com.sakshi.flashsale.order;

import java.util.Optional;

import com.sakshi.flashsale.user.Permission;
import com.sakshi.flashsale.user.UserEntity;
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
    public PlaceOrderResult placeOrder(PlaceOrderRequest request, String idempotencyKey) {
        // Layer 1: a normal retry after the first request finished; no stock or lock touched
        Optional<OrderEntity> previous =
                orderRepository.findWithSaleByUserIdAndIdempotencyKey(request.getUserId(), idempotencyKey);
        if (previous.isPresent()) {
            return replay(previous.get(), request);
        }

        try {
            return new PlaceOrderResult(orderPlacementService.placeOrder(request, idempotencyKey), false);
        } catch (IdempotentReplayException exception) {
            // Layer 2 fired: a parallel retry won; return its order
            OrderEntity existing = orderRepository.findWithSaleById(exception.getOrderId()).orElseThrow();
            return replay(existing, request);
        } catch (ConflictException | ResourceNotFoundException exception) {
            purchaseAttemptService.recordRejection(request, exception.getMessage());
            throw exception;
        }
    }

    // Owners see their own orders, ORDER_READ_ANY sees all; anyone else gets 404, so ids can't be probed
    @Transactional(readOnly = true)
    public OrderDTO getOrderForUser(Long orderId, UserEntity requester) {
        OrderEntity order = orderRepository.findWithSaleById(orderId)
                .filter(found -> requester.hasPermission(Permission.ORDER_READ_ANY)
                        || found.getUserId().equals(requester.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
        return OrderDTO.from(order);
    }

    // Same key must mean the same request; otherwise the client reused a key by mistake
    private PlaceOrderResult replay(OrderEntity order, PlaceOrderRequest request) {
        boolean sameRequest = order.getFlashSale().getId().equals(request.getFlashSaleId())
                && order.getQuantity().equals(request.getQuantity());
        if (!sameRequest) {
            throw new ConflictException("Idempotency key was already used for a different order");
        }
        return new PlaceOrderResult(OrderDTO.from(order), true);
    }
}