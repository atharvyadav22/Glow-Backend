package org.aystudios.Skincare.service;

import org.aystudios.Skincare.dto.OrderResponseDTO;
import org.aystudios.Skincare.dto.PaymentMode;
import org.aystudios.Skincare.entity.OrderEntity;
import org.aystudios.Skincare.entity.OrderStatus;
import org.aystudios.Skincare.entity.PaymentStatus;
import org.aystudios.Skincare.exception.auth.UnauthorizedActionException;
import org.aystudios.Skincare.exception.general.BadRequestException;
import org.aystudios.Skincare.exception.general.ResourceNotFoundException;
import org.aystudios.Skincare.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

// TODO: Implement Proper Payment Gateway
@Service
public class PaymentService {

    private final OrderRepository orderRepository;

    public PaymentService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional
    public OrderResponseDTO simulatePayment(Long userId, Long orderId) {
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));

        if (!Objects.equals(order.getUserId(), userId)) {
            throw new UnauthorizedActionException("You are not authorized to pay for this order");
        }

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cannot pay for a cancelled order");
        }

        if (order.getPaymentMode() == PaymentMode.COD) {
            throw new BadRequestException("COD payment does not require online payment");
        }

        if (order.getPaymentStatus() == PaymentStatus.SUCCESS) {
            throw new BadRequestException("Order has already been paid");
        }

        order.setPaymentStatus(PaymentStatus.SUCCESS);
        order.setStatus(OrderStatus.CONFIRMED);

        orderRepository.save(order);

        return new OrderResponseDTO(
                order.getOrderId(),
                order.getStatus(),
                order.getPaymentMode(),
                order.getTotalPrice()
        );
    }
}
