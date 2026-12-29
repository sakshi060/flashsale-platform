package com.sakshi.flashsale.order;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import com.sakshi.flashsale.stock.StockGate;
import com.sakshi.flashsale.stock.StockReservation;
import com.sakshi.flashsale.user.Permission;
import com.sakshi.flashsale.user.UserEntity;

import io.micrometer.core.instrument.Timer;

@Service
public class OrderService {

    private final OrderPlacementService orderPlacementService;
    private final PurchaseAttemptService purchaseAttemptService;
    private final OrderRepository orderRepository;
    private final OrderMetrics orderMetrics;
    private final StockGate stockGate;

    public OrderService(OrderPlacementService orderPlacementService,
                        PurchaseAttemptService purchaseAttemptService,
                        OrderRepository orderRepository,
                        OrderMetrics orderMetrics,
                        StockGate stockGate) {
        this.orderPlacementService = orderPlacementService;
        this.purchaseAttemptService = purchaseAttemptService;
        this.orderRepository = orderRepository;
        this.orderMetrics = orderMetrics;
        this.stockGate = stockGate;
    }

    // Times every attempt and records how it ended; the order logic itself is in attemptOrder
    public PlaceOrderResult placeOrder(PlaceOrderRequest request, String idempotencyKey) {
        Timer.Sample sample = orderMetrics.start();
        try {
            PlaceOrderResult result = attemptOrder(request, idempotencyKey);
            if (result.replayed()) {
                orderMetrics.replayed(sample);
            } else {
                orderMetrics.placed(sample);
            }
            return result;
        } catch (OrderRejectedException exception) {
            orderMetrics.rejected(sample, exception.getReason().tag());
            throw exception;
        } catch (ResourceNotFoundException exception) {
            orderMetrics.rejected(sample, "not_found");
            throw exception;
        } catch (RuntimeException exception) {
            orderMetrics.failed(sample);       // unexpected: shows up as outcome="error"
            throw exception;
        }
    }

    // Deliberately NOT @Transactional: the order transaction must finish and return its
    // connection to the pool before the rejection is recorded
    private PlaceOrderResult attemptOrder(PlaceOrderRequest request, String idempotencyKey) {
        // Layer 1: a normal retry after the first request finished; no stock or lock touched
        Optional<OrderEntity> previous =
                orderRepository.findWithSaleByUserIdAndIdempotencyKey(request.getUserId(), idempotencyKey);
        if (previous.isPresent()) {
            return replay(previous.get(), request);
        }

        // The gate: most buyers in a sold-out rush stop here, before any connection, transaction or lock.
        // Not written to purchase_attempts on purpose: 9,900 audit rows would put the load back on the DB.
        StockReservation reservation = stockGate.reserve(request.getFlashSaleId(), request.getQuantity());
        if (reservation == StockReservation.SOLD_OUT) {
            throw new OrderRejectedException(RejectionReason.SOLD_OUT_AT_GATE, "Not enough stock left");
        }

        try {
            return new PlaceOrderResult(orderPlacementService.placeOrder(request, idempotencyKey), false);
        } catch (RuntimeException exception) {
            // The DB transaction rolled back, so the units the gate held must go back too
            if (reservation == StockReservation.RESERVED) {
                stockGate.release(request.getFlashSaleId(), request.getQuantity());
            }
            return handleFailure(exception, request);
        }
    }

    private PlaceOrderResult handleFailure(RuntimeException exception, PlaceOrderRequest request) {
        if (exception instanceof IdempotentReplayException replay) {
            // Layer 2 fired: a parallel retry won; return its order
            OrderEntity existing = orderRepository.findWithSaleById(replay.getOrderId()).orElseThrow();
            return replay(existing, request);
        }
        if (exception instanceof ConflictException || exception instanceof ResourceNotFoundException) {
            purchaseAttemptService.recordRejection(request, exception.getMessage());
        }
        throw exception;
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
            throw new OrderRejectedException(RejectionReason.KEY_REUSED,
                    "Idempotency key was already used for a different order");
        }
        return new PlaceOrderResult(OrderDTO.from(order), true);
    }
}