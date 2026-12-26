package com.sakshi.flashsale.ratelimit;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;

// Real filter chain, real Redis counter, real Postgres; limit is 5 orders per 10 seconds per user
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RateLimitIntegrationTest {

    private static final String PASSWORD = "secret123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Test
    void sixthOrderInTheWindow_returns429_withRetryAfter() throws Exception {
        Long saleId = createLiveSale();
        String token = login(signup());

        placeOrder(token, saleId)
                .andExpect(status().isCreated())
                .andExpect(header().string("X-RateLimit-Remaining", "4"));
        for (int i = 0; i < 4; i++) {
            placeOrder(token, saleId).andExpect(status().isCreated());
        }

        placeOrder(token, saleId)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.message", startsWith("Too many requests")));
    }

    @Test
    void limitIsPerUser_soAnotherUserIsUnaffected() throws Exception {
        Long saleId = createLiveSale();
        String greedyToken = login(signup());
        String otherToken = login(signup());

        for (int i = 0; i < 5; i++) {
            placeOrder(greedyToken, saleId).andExpect(status().isCreated());
        }
        placeOrder(greedyToken, saleId).andExpect(status().isTooManyRequests());

        placeOrder(otherToken, saleId).andExpect(status().isCreated());
    }

    private ResultActions placeOrder(String token, Long saleId) throws Exception {
        return mockMvc.perform(post("/api/v1/orders").header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", UUID.randomUUID().toString())     // separate clicks, not retries
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"flashSaleId\":" + saleId + ",\"quantity\":1}"));
    }

    private String signup() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"Tester\"}"))
                .andExpect(status().isCreated());
        return email;
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.accessToken");
    }

    // Per-user purchase limit of 10, so the 6th request is stopped by the rate limiter, not the purchase limit
    private Long createLiveSale() {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(1000);
        Long productId = productRepository.save(product).getId();

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(productId);
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(Instant.now().minus(Duration.ofMinutes(5)));
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(10);
        input.setTotalQuantity(100);
        return flashSaleService.createFlashSale(input).getId();
    }
}