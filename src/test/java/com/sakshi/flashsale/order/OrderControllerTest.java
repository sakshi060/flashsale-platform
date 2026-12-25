package com.sakshi.flashsale.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sakshi.flashsale.security.JwtTokenProvider;
import com.sakshi.flashsale.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.sakshi.flashsale.config.WebSecurityConfig;
import com.sakshi.flashsale.user.Role;
import com.sakshi.flashsale.user.UserEntity;

@WebMvcTest(OrderController.class)
@Import(WebSecurityConfig.class)
class OrderControllerTest {

    // WebSecurityConfig needs these; the slice doesn't load them, so they are mocked
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private UserRepository userRepository;

    // userId 999 in the body must be ignored; the logged-in user is 7
    private static final String BODY = """
            {"flashSaleId":1,"userId":999,"quantity":1}
            """;

    private final UserEntity buyer = new UserEntity(7L, "buyer@test.com", "hash", "Buyer", Role.USER);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void placeOrder_withoutLogin_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void placeOrder_withoutIdempotencyKey_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/orders").with(user(buyer))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void placeOrder_withBlankIdempotencyKey_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/orders").with(user(buyer)).header("Idempotency-Key", " ")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void placeOrder_firstTime_returns201AndUsesLoggedInUser() throws Exception {
        OrderDTO order = new OrderDTO();
        order.setId(5L);
        when(orderService.placeOrder(any(PlaceOrderRequest.class), eq("key-1")))
                .thenReturn(new PlaceOrderResult(order, false));

        mockMvc.perform(post("/api/v1/orders").with(user(buyer)).header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.id").value(5));

        verify(orderService).placeOrder(argThat(request -> request.getUserId().equals(7L)), eq("key-1"));
    }

    @Test
    void placeOrder_replay_returns200WithReplayHeader() throws Exception {
        OrderDTO order = new OrderDTO();
        order.setId(5L);
        when(orderService.placeOrder(any(PlaceOrderRequest.class), eq("key-1")))
                .thenReturn(new PlaceOrderResult(order, true));

        mockMvc.perform(post("/api/v1/orders").with(user(buyer)).header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));
    }

    @Test
    void getOrder_passesLoggedInUserToService() throws Exception {
        OrderDTO order = new OrderDTO();
        order.setId(5L);
        when(orderService.getOrderForUser(eq(5L), any(UserEntity.class))).thenReturn(order);

        mockMvc.perform(get("/api/v1/orders/5").with(user(buyer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(5));

        verify(orderService).getOrderForUser(eq(5L), argThat(requester -> requester.getId().equals(7L)));
    }
}