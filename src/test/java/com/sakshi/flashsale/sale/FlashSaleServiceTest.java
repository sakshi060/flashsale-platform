package com.sakshi.flashsale.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakshi.flashsale.exceptions.BadRequestException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;

@ExtendWith(MockitoExtension.class)
class FlashSaleServiceTest {

    @Mock
    private FlashSaleRepository flashSaleRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private FlashSaleService flashSaleService;

    private final ProductEntity iphone = new ProductEntity(1L, "iPhone 17", "256GB",
            new BigDecimal("79999.00"), 500, Instant.now());

    @Test
    void createFlashSale_whenProductMissing_throwsNotFound() {
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flashSaleService.createFlashSale(saleInput(new BigDecimal("69999.00"), 2, 100)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createFlashSale_whenSalePriceNotLower_throwsBadRequest() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(iphone));

        assertThatThrownBy(() -> flashSaleService.createFlashSale(saleInput(new BigDecimal("79999.00"), 2, 100)))
                .isInstanceOf(BadRequestException.class);
        verify(flashSaleRepository, never()).save(any());
    }

    @Test
    void createFlashSale_createsInventoryWithFullStock() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(iphone));
        when(flashSaleRepository.save(any(FlashSaleEntity.class))).thenAnswer(invocation -> {
            FlashSaleEntity sale = invocation.getArgument(0);
            sale.setId(10L);
            return sale;
        });
        when(inventoryRepository.save(any(InventoryEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FlashSaleDTO result = flashSaleService.createFlashSale(saleInput(new BigDecimal("69999.00"), 2, 100));

        assertThat(result.getId()).isEqualTo(10L);
        assertThat(result.getProductName()).isEqualTo("iPhone 17");
        assertThat(result.getTotalQuantity()).isEqualTo(100);
        assertThat(result.getAvailableQuantity()).isEqualTo(100);
    }

    @Test
    void statusAt_returnsCorrectStatusForEachTimeWindow() {
        FlashSaleEntity sale = new FlashSaleEntity();
        sale.setStartTime(Instant.parse("2026-12-20T12:00:00Z"));
        sale.setEndTime(Instant.parse("2026-12-20T12:30:00Z"));

        assertThat(FlashSaleService.statusAt(sale, Instant.parse("2026-12-20T11:59:00Z"))).isEqualTo(SaleStatus.SCHEDULED);
        assertThat(FlashSaleService.statusAt(sale, Instant.parse("2026-12-20T12:10:00Z"))).isEqualTo(SaleStatus.LIVE);
        assertThat(FlashSaleService.statusAt(sale, Instant.parse("2026-12-20T12:30:00Z"))).isEqualTo(SaleStatus.ENDED);
    }

    private FlashSaleDTO saleInput(BigDecimal salePrice, int perUserLimit, int totalQuantity) {
        FlashSaleDTO dto = new FlashSaleDTO();
        dto.setProductId(1L);
        dto.setSalePrice(salePrice);
        dto.setStartTime(Instant.now());
        dto.setEndTime(Instant.now().plusSeconds(1800));
        dto.setPerUserLimit(perUserLimit);
        dto.setTotalQuantity(totalQuantity);
        return dto;
    }
}