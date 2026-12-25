package com.sakshi.flashsale.user;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.jayway.jsonpath.JsonPath;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;

// Real filter chain, real BCrypt, real Postgres
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityIntegrationTest {

    private static final String PASSWORD = "secret123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private FlashSaleService flashSaleService;

    @Test
    void productList_isPublic() throws Exception {
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk());
    }

    @Test
    void placeOrder_withoutLogin_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"flashSaleId\":1,\"quantity\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createProduct_asNormalUser_returns403() throws Exception {
        String email = signup();

        mockMvc.perform(post("/api/v1/products").with(httpBasic(email, PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":10.00,\"stock\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongPassword_returns401() throws Exception {
        String email = signup();

        mockMvc.perform(get("/api/v1/orders/1").with(httpBasic(email, "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signup_withSameEmailTwice_returns409() throws Exception {
        String email = signup();

        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody(email)))
                .andExpect(status().isConflict());
    }

    @Test
    void order_usesLoggedInUser_andIsHiddenFromOtherUsers() throws Exception {
        Long saleId = createLiveSale();
        String owner = signup();
        String stranger = signup();

        // userId 999 in the body is ignored; the order belongs to the logged-in owner
        String response = mockMvc.perform(post("/api/v1/orders").with(httpBasic(owner, PASSWORD))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flashSaleId\":" + saleId + ",\"userId\":999,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number orderId = JsonPath.read(response, "$.data.id");
        Number orderUserId = JsonPath.read(response, "$.data.userId");

        mockMvc.perform(get("/api/v1/orders/{id}", orderId).with(httpBasic(owner, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(orderUserId));

        mockMvc.perform(get("/api/v1/orders/{id}", orderId).with(httpBasic(stranger, PASSWORD)))
                .andExpect(status().isNotFound());
    }

    // Signs up a fresh user through the real endpoint and returns the email
    private String signup() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("USER"));
        return email;
    }

    private String signupBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"Tester\"}";
    }

    private Long createLiveSale() {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        ProductEntity savedProduct = productRepository.save(product);

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(savedProduct.getId());
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(Instant.now().minus(Duration.ofMinutes(5)));
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(5);
        input.setTotalQuantity(10);
        return flashSaleService.createFlashSale(input).getId();
    }
}