package com.sakshi.flashsale.order;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlaceOrderRequest {

    @NotNull(message = "Flash sale id cannot be null")
    private Long flashSaleId;

    // Temporary: comes from the logged-in user once JWT is added
    @NotNull(message = "User id cannot be null")
    @Positive(message = "User id must be positive")
    private Long userId;

    @NotNull(message = "Quantity cannot be null")
    @Positive(message = "Quantity must be at least 1")
    private Integer quantity;
}