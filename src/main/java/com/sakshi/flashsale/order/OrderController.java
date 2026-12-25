package com.sakshi.flashsale.order;

import com.sakshi.flashsale.user.UserEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping(path = "/api/v1/orders")
@Tag(name = "Orders", description = "Place and view flash sale orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderDTO> placeOrder(
            @AuthenticationPrincipal UserEntity currentUser,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 64) String idempotencyKey,
            @RequestBody @Valid PlaceOrderRequest request) {
        request.setUserId(currentUser.getId());          // never trust a user id sent by the client
        PlaceOrderResult result = orderService.placeOrder(request, idempotencyKey);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result.order());
    }

    @GetMapping(path = "/{orderId}")
    public ResponseEntity<OrderDTO> getOrderById(@AuthenticationPrincipal UserEntity currentUser,
                                                 @PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.getOrderForUser(orderId, currentUser));
    }
}