package org.aystudios.Skincare.security;

import org.aystudios.Skincare.dto.PaymentMode;
import org.aystudios.Skincare.entity.OrderEntity;
import org.aystudios.Skincare.entity.OrderStatus;
import org.aystudios.Skincare.entity.PaymentStatus;
import org.aystudios.Skincare.repository.OrderRepository;
import org.aystudios.Skincare.service.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private OrderRepository orderRepository;

    private String userToken;
    private String otherUserToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        orderRepository.deleteAll();
        userToken = "Bearer " + jwtTokenService.generateAccessToken(1L, "user@example.com", "USER");
        otherUserToken = "Bearer " + jwtTokenService.generateAccessToken(2L, "other@example.com", "USER");
        adminToken = "Bearer " + jwtTokenService.generateAccessToken(99L, "admin@example.com", "ADMIN");
    }

    @Test
    void unauthenticatedProtectedRequestReturns401Json() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.path").value("/api/cart"));
    }

    @Test
    void invalidBearerTokenReturns401Json() throws Exception {
        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void publicAuthAndCatalogRoutesAreAccessibleWithoutToken() throws Exception {
        mockMvc.perform(get("/api/auth/test"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk());
    }

    @Test
    void regularUserReceives403OnAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/users").header("Authorization", userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/cart/all").header("Authorization", userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(patch("/api/order/1/status")
                        .param("orderStatus", "SHIPPED")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(delete("/api/order/1").header("Authorization", userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/products")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminCanAccessAdminEndpoints() throws Exception {
        OrderEntity order = createOrder(1L, OrderStatus.CREATED, PaymentMode.CARD, PaymentStatus.INITIATED);

        mockMvc.perform(get("/api/admin/users").header("Authorization", adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/cart/all").header("Authorization", adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/order/{orderId}/status", order.getOrderId())
                        .param("orderStatus", "SHIPPED")
                        .header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));
    }

    @Test
    void paymentEnforcesOrderOwnershipAndIdempotency() throws Exception {
        OrderEntity order = createOrder(1L, OrderStatus.CREATED, PaymentMode.CARD, PaymentStatus.INITIATED);

        // User 2 attempting to pay User 1's order -> 403 FORBIDDEN
        mockMvc.perform(post("/api/payment/{orderId}/pay", order.getOrderId())
                        .header("Authorization", otherUserToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        OrderEntity unchanged = orderRepository.findById(order.getOrderId()).orElseThrow();
        assertEquals(PaymentStatus.INITIATED, unchanged.getPaymentStatus());

        // Owner pays -> 200 OK
        mockMvc.perform(post("/api/payment/{orderId}/pay", order.getOrderId())
                        .header("Authorization", userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        OrderEntity paid = orderRepository.findById(order.getOrderId()).orElseThrow();
        assertEquals(PaymentStatus.SUCCESS, paid.getPaymentStatus());

        // Duplicate payment attempt -> 400 BAD_REQUEST
        mockMvc.perform(post("/api/payment/{orderId}/pay", order.getOrderId())
                        .header("Authorization", userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void paymentRejectsCodAndCancelledOrders() throws Exception {
        OrderEntity codOrder = createOrder(1L, OrderStatus.CONFIRMED, PaymentMode.COD, PaymentStatus.INITIATED);
        OrderEntity cancelledOrder = createOrder(1L, OrderStatus.CANCELLED, PaymentMode.CARD, PaymentStatus.INITIATED);

        mockMvc.perform(post("/api/payment/{orderId}/pay", codOrder.getOrderId())
                        .header("Authorization", userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(post("/api/payment/{orderId}/pay", cancelledOrder.getOrderId())
                        .header("Authorization", userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(post("/api/payment/999999/pay")
                        .header("Authorization", userToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void corsAllowsConfiguredOriginAndRejectsUnknownOrigin() throws Exception {
        mockMvc.perform(options("/api/products")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

        mockMvc.perform(options("/api/products")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    private OrderEntity createOrder(Long userId, OrderStatus status, PaymentMode mode, PaymentStatus paymentStatus) {
        OrderEntity order = new OrderEntity();
        order.setUserId(userId);
        order.setStatus(status);
        order.setPaymentMode(mode);
        order.setPaymentStatus(paymentStatus);
        order.setTotalPrice(BigDecimal.valueOf(499.00));
        order.setCreatedAt(LocalDateTime.now());
        return orderRepository.save(order);
    }
}
