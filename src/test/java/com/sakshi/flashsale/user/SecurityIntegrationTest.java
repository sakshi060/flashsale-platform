package com.sakshi.flashsale.user;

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
import com.sakshi.flashsale.security.JwtProperties;
import com.sakshi.flashsale.security.JwtTokenProvider;

// Real filter chain, real JWT, real BCrypt, real Postgres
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

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void productList_isPublic() throws Exception {
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk());
    }

    @Test
    void placeOrder_withoutToken_returns401InOurJsonShape() throws Exception {
        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"flashSaleId\":1,\"quantity\":1}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Authentication required"));
    }

    @Test
    void login_withWrongPassword_returns401() throws Exception {
        String email = signup();

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid email or password"));
    }

    @Test
    void garbageToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/orders/1").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid or expired token"));
    }

    @Test
    void expiredToken_returns401() throws Exception {
        String email = signup();
        UserEntity user = userRepository.findByEmail(email).orElseThrow();
        // Same secret as the app, negative lifetime: a genuine but expired token
        String expired = new JwtTokenProvider(new JwtProperties(jwtProperties.secret(), Duration.ofSeconds(-1)))
                .generateAccessToken(user);

        mockMvc.perform(get("/api/v1/orders/1").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Invalid or expired token"));
    }

    @Test
    void createProduct_asNormalUser_returns403() throws Exception {
        String token = login(signup());

        mockMvc.perform(post("/api/v1/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":10.00,\"stock\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.message").value("Access denied"));
    }

    @Test
    void signup_withSameEmailTwice_returns409() throws Exception {
        String email = signup();

        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody(email)))
                .andExpect(status().isConflict());
    }

    @Test
    void order_usesTokenUser_andIsHiddenFromOtherUsers() throws Exception {
        Long saleId = createLiveSale();
        String ownerToken = login(signup());
        String strangerToken = login(signup());

        // userId 999 in the body is ignored; the order belongs to the token's user
        String response = mockMvc.perform(post("/api/v1/orders").header("Authorization", "Bearer " + ownerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flashSaleId\":" + saleId + ",\"userId\":999,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number orderId = JsonPath.read(response, "$.data.id");
        Number orderUserId = JsonPath.read(response, "$.data.userId");

        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(orderUserId));

        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isNotFound());
    }

    // Signs up a fresh user through the real endpoint and returns the email
    private String signup() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody(email)))
                .andExpect(status().isCreated());
        return email;
    }

    // Logs in through the real endpoint and returns the access token
    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.accessToken");
    }

    private String signupBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"Tester\"}";
    }

    private String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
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