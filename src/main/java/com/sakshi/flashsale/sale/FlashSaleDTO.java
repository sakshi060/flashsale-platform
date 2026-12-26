package com.sakshi.flashsale.sale;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FlashSaleDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    @NotNull(message = "Product id cannot be null")
    private Long productId;

    private String productName;

    @NotNull(message = "Sale price cannot be null")
    @DecimalMin(value = "0.01", message = "Sale price must be greater than 0")
    @Digits(integer = 10, fraction = 2, message = "Sale price can have at most 2 decimal places")
    private BigDecimal salePrice;

    @NotNull(message = "Start time cannot be null")
    private Instant startTime;

    @NotNull(message = "End time cannot be null")
    @Future(message = "End time must be in the future")
    private Instant endTime;

    @NotNull(message = "Per-user limit cannot be null")
    @Positive(message = "Per-user limit must be at least 1")
    private Integer perUserLimit;

    @NotNull(message = "Total quantity cannot be null")
    @Positive(message = "Total quantity must be at least 1")
    private Integer totalQuantity;

    private Integer availableQuantity;

    private SaleStatus status;

    @JsonIgnore
    @AssertTrue(message = "End time must be after start time")
    public boolean isEndTimeAfterStartTime() {
        return startTime == null || endTime == null || endTime.isAfter(startTime);
    }
}