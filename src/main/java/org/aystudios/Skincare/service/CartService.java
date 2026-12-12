package org.aystudios.Skincare.service;

import org.aystudios.Skincare.dto.*;
import org.aystudios.Skincare.entity.CartItemEntity;
import org.aystudios.Skincare.entity.ProductEntity;
import org.aystudios.Skincare.entity.UserEntity;
import org.aystudios.Skincare.exception.auth.UserNotFoundException;
import org.aystudios.Skincare.exception.product.ProductNotFoundException;
import org.aystudios.Skincare.mapper.CartMapper;
import org.aystudios.Skincare.mapper.UserMapper;
import org.aystudios.Skincare.repository.CartRepository;
import org.aystudios.Skincare.repository.ProductRepository;
import org.aystudios.Skincare.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
@Service
public class CartService {

    private final CartRepository cartRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public CartService(CartRepository cartRepository, UserRepository userRepository, ProductRepository productRepository) {
        this.cartRepository = cartRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    // ----- Cart Response Builder -----
    // NOTE: package-private so Spring's proxy can apply @Transactional
    @Transactional(readOnly = true)
    CartResponseDTO buildCartResponse(Long userId) {

        List<CartItemEntity> cartItems = cartRepository.findByUserId(userId);
        List<CartItemResponseDTO> response = new ArrayList<>();
        BigDecimal totalPrice = BigDecimal.ZERO;

        for(CartItemEntity item: cartItems){
            BigDecimal itemTotal = item.getProduct().getDiscountPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            totalPrice = totalPrice.add(itemTotal);
            response.add(CartMapper.toResponse(item));
        }

        return new CartResponseDTO(response, totalPrice);
    }

    // ----- Add to Cart -----
    @Transactional
    public CartResponseDTO addToCart(Long userId, CartRequestDTO dto) {

        UserEntity userEntity = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));
        ProductEntity productEntity = productRepository.findById(dto.getProductId())
                .orElseThrow(ProductNotFoundException::new);

        CartItemEntity cartItemEntity = cartRepository.findByUserAndProduct(userEntity, productEntity)
                .orElse(null);

        if(cartItemEntity == null){
            cartItemEntity = new CartItemEntity(null, userEntity, productEntity, dto.getQuantity());
        }
        else {
            cartItemEntity.setQuantity(cartItemEntity.getQuantity() + dto.getQuantity());
        }

        cartRepository.save(cartItemEntity);
        return buildCartResponse(userEntity.getId());
    }

    // ----- Get Cart Items -----
    public CartResponseDTO getMyCart(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found with id: " + userId);
        }
        return buildCartResponse(userId);
    }


    // ----- Remove Item -----
    @Transactional
    public CartResponseDTO removeItem(Long userId, Long productId) {

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));

        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(ProductNotFoundException::new);

        cartRepository.deleteByUserAndProduct(user, product);

        return buildCartResponse(user.getId());
    }

    // TODO: Fix N+1 Query by using Joins
    // ----- Get All Cart Items -----
    public List<CartItemResponseDTO> getAllCartItems(){

        List<CartItemEntity> entity = cartRepository.findAll();

        return entity.stream().map(CartMapper::toResponse).toList();
    }

    // ----- Cart Checkout -----
    public CartCheckoutResponseDTO checkout(Long userId){

        UserEntity userEntity = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));
        UserProfileResponseDTO userProfile = UserMapper.toDTO(userEntity);

        List<PaymentMode> paymentModes = List.of(PaymentMode.values());

        return new CartCheckoutResponseDTO(userProfile, buildCartResponse(userEntity.getId()), paymentModes);
    }
}
