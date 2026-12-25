package com.sakshi.flashsale.product;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Optional;

import com.sakshi.flashsale.config.WebSecurityConfig;
import com.sakshi.flashsale.security.JwtTokenProvider;
import com.sakshi.flashsale.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
@Import(WebSecurityConfig.class)
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    // WebSecurityConfig needs these; the slice doesn't load them, so they are mocked
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    @WithMockUser(authorities = "PRODUCT_WRITE")
    void createNewProduct_withValidBody_returns201WrappedInApiResponse() throws Exception {
        when(productService.createNewProduct(any(ProductDTO.class)))
                .thenReturn(new ProductDTO(1L, "iPhone 17", "256GB", new BigDecimal("79999.00"), 500, null, null));
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"iPhone 17","description":"256GB","price":79999.00,"stock":500}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.name").value("iPhone 17"))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @WithMockUser(authorities = "PRODUCT_WRITE")
    void createNewProduct_withInvalidBody_returns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","price":-5,"stock":10}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.subErrors", hasSize(2)));

        verifyNoInteractions(productService);
    }

    @Test
    void getProductById_whenMissing_returns404WithMessage() throws Exception {
        when(productService.getProductById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/products/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.message").value("Product not found with id: 99"));
    }
}