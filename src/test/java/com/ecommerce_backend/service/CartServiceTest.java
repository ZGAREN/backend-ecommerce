package com.ecommerce_backend.service;

import com.ecommerce_backend.dto.AddToCartRequest;
import com.ecommerce_backend.dto.CartResponse;
import com.ecommerce_backend.entity.Cart;
import com.ecommerce_backend.entity.Product;
import com.ecommerce_backend.entity.User;
import com.ecommerce_backend.exception.InsufficientStockException;
import com.ecommerce_backend.exception.ResourceNotFoundException;
import com.ecommerce_backend.repository.CartRepository;
import com.ecommerce_backend.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private CartService cartService;

    private User user;
    private Product product;
    private Cart cart;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("test@test.com").build();

        product = Product.builder()
                .id(1L)
                .name("iPhone 15")
                .price(BigDecimal.valueOf(999.99))
                .stockQuantity(10)
                .build();

        cart = Cart.builder().id(1L).user(user).build();
    }

    @Test
    void addToCart_devraitAjouterUnNouveauProduit() {
        // GIVEN
        AddToCartRequest request = new AddToCartRequest();
        request.setProductId(1L);
        request.setQuantity(2);

        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(cartRepository.save(any(Cart.class))).thenReturn(cart);

        // WHEN
        CartResponse response = cartService.addToCart(user, request);

        // THEN
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(response.getTotalAmount()).isEqualByComparingTo("1999.98");
    }

    @Test
    void addToCart_devraitRefuserSiStockInsuffisant() {
        // GIVEN
        AddToCartRequest request = new AddToCartRequest();
        request.setProductId(1L);
        request.setQuantity(9999); // largement au-dessus du stock (10)

        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        // WHEN + THEN
        assertThrows(InsufficientStockException.class,
                () -> cartService.addToCart(user, request));
    }

    @Test
    void addToCart_devraitEchouerSiProduitInexistant() {
        // GIVEN
        AddToCartRequest request = new AddToCartRequest();
        request.setProductId(999L);
        request.setQuantity(1);

        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(productRepository.findById(999L)).thenReturn(Optional.empty());

        // WHEN + THEN
        assertThrows(ResourceNotFoundException.class,
                () -> cartService.addToCart(user, request));
    }
}