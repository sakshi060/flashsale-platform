package com.sakshi.flashsale.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;

import com.sakshi.flashsale.exceptions.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Spy
    private ModelMapper modelMapper = new ModelMapper();

    @InjectMocks
    private ProductService productService;

    @Test
    void createNewProduct_ignoresIdSentByClient() {
        ProductDTO input = new ProductDTO(99L, "iPhone 17", "256GB", new BigDecimal("79999.00"), 500, null);
        when(productRepository.save(any(ProductEntity.class))).thenAnswer(invocation -> {
            ProductEntity entity = invocation.getArgument(0);
            assertThat(entity.getId()).isNull();
            entity.setId(1L);
            return entity;
        });

        ProductDTO saved = productService.createNewProduct(input);

        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getName()).isEqualTo("iPhone 17");
    }

    @Test
    void getProductById_whenMissing_returnsEmpty() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<ProductDTO> result = productService.getProductById(99L);

        assertThat(result).isEmpty();
    }

    @Test
    void updateProductById_whenMissing_throwsNotFoundAndSavesNothing() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());
        ProductDTO update = new ProductDTO(null, "X", null, new BigDecimal("10.00"), 1, null);

        assertThatThrownBy(() -> productService.updateProductById(99L, update))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
        verify(productRepository, never()).save(any());
    }

    @Test
    void updatePartialProductById_ignoresIdAndConvertsPrice() {
        ProductEntity existing = new ProductEntity(1L, "iPhone 17", "256GB",
                new BigDecimal("79999.00"), 500, Instant.now());
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(ProductEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductDTO result = productService.updatePartialProductById(1L,
                Map.of("id", 50, "stock", 450, "price", 74999.5));

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getStock()).isEqualTo(450);
        assertThat(result.getPrice()).isEqualByComparingTo("74999.5");
    }
}