package com.sakshi.flashsale.order;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    private static final String BODY = """
            {"flashSaleId":1,"userId":1,"quantity":1}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void placeOrder_withoutIdempotencyKey_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void placeOrder_withBlankIdempotencyKey_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", " ")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void placeOrder_firstTime_returns201() throws Exception {
        OrderDTO order = new OrderDTO();
        order.setId(5L);
        when(orderService.placeOrder(any(PlaceOrderRequest.class), eq("key-1")))
                .thenReturn(new PlaceOrderResult(order, false));

        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.id").value(5));
    }

    @Test
    void placeOrder_replay_returns200WithReplayHeader() throws Exception {
        OrderDTO order = new OrderDTO();
        order.setId(5L);
        when(orderService.placeOrder(any(PlaceOrderRequest.class), eq("key-1")))
                .thenReturn(new PlaceOrderResult(order, true));

        mockMvc.perform(post("/api/v1/orders").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.id").value(5));
    }
}