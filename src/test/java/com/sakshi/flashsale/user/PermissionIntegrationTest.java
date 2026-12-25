package com.sakshi.flashsale.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

// Every permission checked through the real filter chain, real tokens and real Postgres
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PermissionIntegrationTest {

    private static final String PASSWORD = "secret123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    void createSale_asPlainUser_returns403() throws Exception {
        String token = login(signup(Role.USER));

        mockMvc.perform(post("/api/v1/flash-sales").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(saleBody(createProduct())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.message").value("Access denied"));
    }

    @Test
    void salesManager_canCreateSale_butCannotCreateProduct() throws Exception {
        String token = login(signup(Role.SALES_MANAGER));

        mockMvc.perform(post("/api/v1/flash-sales").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(saleBody(createProduct())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":10.00,\"stock\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteProduct_needsDeletePermission() throws Exception {
        Long productId = createProduct();

        mockMvc.perform(delete("/api/v1/products/{id}", productId)
                        .header("Authorization", "Bearer " + login(signup(Role.SALES_MANAGER))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/products/{id}", productId)
                        .header("Authorization", "Bearer " + login(signup(Role.ADMIN))))
                .andExpect(status().isOk());
    }

    @Test
    void promotion_appliesOnTheNextRequest_withTheSameToken() throws Exception {
        String userEmail = signup(Role.USER);
        String userToken = login(userEmail);
        String adminToken = login(signup(Role.ADMIN));
        Long userId = userRepository.findByEmail(userEmail).orElseThrow().getId();

        mockMvc.perform(post("/api/v1/flash-sales").header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(saleBody(createProduct())))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/users/{id}/role", userId).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SALES_MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SALES_MANAGER"));

        // Same token, no new login: the filter reloads the user from the database on every request
        mockMvc.perform(post("/api/v1/flash-sales").header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(saleBody(createProduct())))
                .andExpect(status().isCreated());
    }

    @Test
    void changeRole_asPlainUser_returns403() throws Exception {
        String token = login(signup(Role.USER));
        Long otherId = userRepository.findByEmail(signup(Role.USER)).orElseThrow().getId();

        mockMvc.perform(put("/api/v1/admin/users/{id}/role", otherId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void changeOwnRole_returns400() throws Exception {
        String adminEmail = signup(Role.ADMIN);
        Long adminId = userRepository.findByEmail(adminEmail).orElseThrow().getId();

        mockMvc.perform(put("/api/v1/admin/users/{id}/role", adminId).header("Authorization", "Bearer " + login(adminEmail))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("You cannot change your own role"));
    }

    @Test
    void changeRole_ofUnknownUser_returns404() throws Exception {
        mockMvc.perform(put("/api/v1/admin/users/{id}/role", 999_999L)
                        .header("Authorization", "Bearer " + login(signup(Role.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isNotFound());
    }

    // Signs up through the real endpoint (always USER), then sets the role directly, like an ops script would
    private String signup(Role role) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"Tester\"}"))
                .andExpect(status().isCreated());
        if (role != Role.USER) {
            UserEntity user = userRepository.findByEmail(email).orElseThrow();
            user.setRole(role);
            userRepository.save(user);
        }
        return email;
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.data.accessToken");
    }

    private Long createProduct() {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        return productRepository.save(product).getId();
    }

    private String saleBody(Long productId) {
        return "{\"productId\":" + productId + ",\"salePrice\":49999.00"
                + ",\"startTime\":\"" + Instant.now().minus(Duration.ofMinutes(5)) + "\""
                + ",\"endTime\":\"" + Instant.now().plus(Duration.ofHours(2)) + "\""
                + ",\"perUserLimit\":2,\"totalQuantity\":10}";
    }
}