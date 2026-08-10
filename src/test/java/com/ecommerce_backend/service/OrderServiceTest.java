package com.ecommerce_backend.service;

import com.ecommerce_backend.dto.OrderResponse;
import com.ecommerce_backend.entity.*;
import com.ecommerce_backend.exception.InsufficientStockException;
import com.ecommerce_backend.exception.ResourceNotFoundException;
import com.ecommerce_backend.exception.UnauthorizedAccessException;
import com.ecommerce_backend.repository.CartRepository;
import com.ecommerce_backend.repository.OrderRepository;
import com.ecommerce_backend.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private OrderService orderService;

    private User user;
    private Product product;
    private Cart cart;
    private CartItem cartItem;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("test@test.com").build();

        product = Product.builder()
                .id(1L)
                .name("iPhone 15")
                .price(BigDecimal.valueOf(999.99))
                .stockQuantity(10)
                .build();

        cart = Cart.builder().id(1L).user(user).items(new ArrayList<>()).build();

        cartItem = CartItem.builder()
                .id(1L)
                .cart(cart)
                .product(product)
                .quantity(2)
                .build();

        cart.getItems().add(cartItem);
    }

    @Test
    void createOrderFromCart_devraitCreerLaCommandeEtDecrementerLeStock() {
        // GIVEN
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // WHEN
        OrderResponse response = orderService.createOrderFromCart(user);

        // THEN
        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getTotalAmount()).isEqualByComparingTo("1999.98");
        assertThat(response.getStatus()).isEqualTo("EN_ATTENTE");

        // Vérifie que le stock a bien été décrémenté : 10 - 2 = 8
        assertThat(product.getStockQuantity()).isEqualTo(8);

        // Vérifie que le panier a bien été vidé
        assertThat(cart.getItems()).isEmpty();

        // Vérifie que save() a bien été appelé sur le produit et le panier
        verify(productRepository, times(1)).save(product);
        verify(cartRepository, times(1)).save(cart);
    }

    @Test
    void createOrderFromCart_devraitRefuserSiStockInsuffisant() {
        // GIVEN : le panier demande 2, mais le stock ne contient que 1
        product.setStockQuantity(1);
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));

        // WHEN + THEN
        assertThrows(InsufficientStockException.class,
                () -> orderService.createOrderFromCart(user));

        // Vérifie qu'AUCUNE commande n'a été sauvegardée (transaction annulée)
        verify(orderRepository, never()).save(any());
    }

    @Test
    void createOrderFromCart_devraitRefuserSiPanierVide() {
        // GIVEN
        cart.getItems().clear();
        when(cartRepository.findByUserId(1L)).thenReturn(Optional.of(cart));

        // WHEN + THEN
        assertThrows(InsufficientStockException.class,
                () -> orderService.createOrderFromCart(user));
    }

    @Test
    void getOrderById_devraitRefuserAccesAUneCommandeDuneAutrePersonne() {
        // GIVEN
        User autreUtilisateur = User.builder().id(2L).email("autre@test.com").build();

        Order order = Order.builder()
                .id(1L)
                .user(autreUtilisateur) // la commande appartient à quelqu'un d'autre
                .items(new ArrayList<>())
                .totalAmount(BigDecimal.ZERO)
                .status(Order.OrderStatus.EN_ATTENTE)
                .build();

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

        // WHEN + THEN
        assertThrows(UnauthorizedAccessException.class,
                () -> orderService.getOrderById(user, 1L));
    }

    @Test
    void getOrderById_devraitEchouerSiCommandeInexistante() {
        // GIVEN
        when(orderRepository.findById(999L)).thenReturn(Optional.empty());

        // WHEN + THEN
        assertThrows(ResourceNotFoundException.class,
                () -> orderService.getOrderById(user, 999L));
    }
}