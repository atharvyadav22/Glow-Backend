package org.aystudios.Skincare.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.aystudios.Skincare.dto.MyOrderResponseDTO;
import org.aystudios.Skincare.dto.OrderRequestDTO;
import org.aystudios.Skincare.dto.OrderResponseDTO;
import org.aystudios.Skincare.entity.OrderStatus;
import org.aystudios.Skincare.security.CustomUserDetails;
import org.aystudios.Skincare.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/order")
@Tag(name = "4. Orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponseDTO> createOrder(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody OrderRequestDTO dto
    ) {
        return ResponseEntity.ok(orderService.createOrder(user.getId(), dto));
    }

    @GetMapping
    public ResponseEntity<List<MyOrderResponseDTO>> getOrders(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(orderService.getMyOrders(user.getId()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{orderId}/status")
    public ResponseEntity<OrderResponseDTO> updateOrderStatus(
            @PathVariable Long orderId,
            @RequestParam OrderStatus orderStatus
    ) {
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, orderStatus));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{orderId}")
    public ResponseEntity<String> deleteOrder(@PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.deleteOrder(orderId));
    }
}
