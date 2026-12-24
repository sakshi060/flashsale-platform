package com.sakshi.flashsale.order;

import java.math.BigDecimal;
import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderDTO {

    private Long id;
    private Long flashSaleId;
    private String productName;
    private Long userId;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal totalAmount;
    private OrderStatus status;
    private Instant createdAt;

    public static OrderDTO from(OrderEntity order) {
        return new OrderDTO(order.getId(), order.getFlashSale().getId(),
                order.getFlashSale().getProduct().getName(), order.getUserId(), order.getQuantity(),
                order.getUnitPrice(), order.getTotalAmount(), order.getStatus(), order.getCreatedAt());
    }
}

