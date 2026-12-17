package com.sakshi.flashsale.sale;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.config.JpaAuditingConfig;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, JpaAuditingConfig.class})
class FlashSaleRepositoryTest {

    @Autowired
    private FlashSaleRepository flashSaleRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private TestEntityManager testEntityManager;

    @Test
    void findLiveSales_returnsOnlyRunningSales_withProductAlreadyLoaded() {
        ProductEntity product = productRepository.save(
                new ProductEntity(null, "iPhone 17", "256GB", new BigDecimal("79999.00"), 500));
        Instant now = Instant.now();

        FlashSaleEntity liveSale = flashSaleRepository.save(sale(product, now.minusSeconds(600), now.plusSeconds(600)));
        flashSaleRepository.save(sale(product, now.plusSeconds(3600), now.plusSeconds(7200)));
        flashSaleRepository.save(sale(product, now.minusSeconds(7200), now.minusSeconds(3600)));

        testEntityManager.flush();
        testEntityManager.clear();

        List<FlashSaleEntity> result = flashSaleRepository.findByStartTimeBeforeAndEndTimeAfter(now, now);

        assertThat(result).extracting(FlashSaleEntity::getId).containsExactly(liveSale.getId());
        assertThat(Hibernate.isInitialized(result.get(0).getProduct())).isTrue();
    }

    private FlashSaleEntity sale(ProductEntity product, Instant start, Instant end) {
        return new FlashSaleEntity(null, product, new BigDecimal("69999.00"), start, end, 2);
    }
}