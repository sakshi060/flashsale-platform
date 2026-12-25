package com.sakshi.flashsale.order;

import com.fasterxml.jackson.annotation.JsonIgnore;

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

    // Set by the controller from the logged-in user; never read from the request body
    @JsonIgnore
    private Long userId;

    @NotNull(message = "Quantity cannot be null")
    @Positive(message = "Quantity must be at least 1")
    private Integer quantity;
}