package com.sakshi.flashsale.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.config.CacheConfig;

// Real Postgres + real Redis; the repository is a spy so we can count database reads
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ProductCacheIntegrationTest {

    @Autowired
    private ProductService productService;

    @MockitoSpyBean
    private ProductRepository productRepository;

    @Autowired
    private CacheManager cacheManager;

    @Test
    void secondRead_comesFromRedis_notTheDatabase() {
        Long id = saveProduct("Pixel 10");

        productService.getProductById(id);
        productService.getProductById(id);

        verify(productRepository, times(1)).findById(id);                    // only the first read hit the DB
        assertThat(cacheManager.getCache(CacheConfig.PRODUCTS).get(id)).isNotNull();
    }

    @Test
    void update_evictsTheEntry_soTheNextReadSeesNewData() {
        Long id = saveProduct("Pixel 10");
        productService.getProductById(id);                                   // now cached

        productService.updatePartialProductById(id, Map.of("name", "Pixel 10 Pro"));

        assertThat(cacheManager.getCache(CacheConfig.PRODUCTS).get(id)).isNull();
        assertThat(productService.getProductById(id)).get()
                .extracting(ProductDTO::getName).isEqualTo("Pixel 10 Pro");
    }

    @Test
    void missingProduct_isNotCached() {
        assertThat(productService.getProductById(999_999L)).isEmpty();

        assertThat(cacheManager.getCache(CacheConfig.PRODUCTS).get(999_999L)).isNull();
    }

    private Long saveProduct(String name) {
        ProductEntity product = new ProductEntity();
        product.setName(name);
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        return productRepository.save(product).getId();
    }
}