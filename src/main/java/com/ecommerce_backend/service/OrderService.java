package com.ecommerce_backend.service;

import com.ecommerce_backend.dto.OrderItemResponse;
import com.ecommerce_backend.dto.OrderResponse;
import com.ecommerce_backend.entity.*;
import com.ecommerce_backend.exception.InsufficientStockException;
import com.ecommerce_backend.exception.ResourceNotFoundException;
import com.ecommerce_backend.exception.UnauthorizedAccessException;
import com.ecommerce_backend.repository.CartRepository;
import com.ecommerce_backend.repository.OrderRepository;
import com.ecommerce_backend.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final CartRepository cartRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;

    @Transactional
    public OrderResponse createOrderFromCart(User user) {

        Cart cart = cartRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Panier introuvable"));

        if (cart.getItems().isEmpty()) {
            throw new InsufficientStockException("Le panier est vide");
        }

        // 1. Vérifier le stock pour CHAQUE article avant de créer quoi que ce soit
        for (CartItem cartItem : cart.getItems()) {
            Product product = cartItem.getProduct();
            if (product.getStockQuantity() < cartItem.getQuantity()) {
                throw new InsufficientStockException(
                        "Stock insuffisant pour: " + product.getName()
                                + " (disponible: " + product.getStockQuantity()
                                + ", demandé: " + cartItem.getQuantity() + ")"
                );
            }
        }

        // 2. Créer la commande
        Order order = Order.builder()
                .user(user)
                .status(Order.OrderStatus.EN_ATTENTE)
                .createdAt(LocalDateTime.now())
                .totalAmount(BigDecimal.ZERO)
                .build();

        BigDecimal total = BigDecimal.ZERO;

        // 3. Créer les OrderItem à partir des CartItem (on "fige" prix + nom)
        for (CartItem cartItem : cart.getItems()) {
            Product product = cartItem.getProduct();

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .product(product)
                    .quantity(cartItem.getQuantity())
                    .unitPrice(product.getPrice())
                    .productName(product.getName())
                    .build();

            order.getItems().add(orderItem);

            total = total.add(product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));

            // 4. Décrémenter le stock
            product.setStockQuantity(product.getStockQuantity() - cartItem.getQuantity());
            productRepository.save(product);
        }

        order.setTotalAmount(total);
        Order savedOrder = orderRepository.save(order);

        // 5. Vider le panier
        cart.getItems().clear();
        cartRepository.save(cart);

        return toResponse(savedOrder);
    }

    public List<OrderResponse> getUserOrders(User user) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public OrderResponse getOrderById(User user, Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Commande non trouvée"));

        if (!order.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("Accès refusé à cette commande");
        }

        return toResponse(order);
    }

    private OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProductName(),
                        item.getUnitPrice(),
                        item.getQuantity(),
                        item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()))
                ))
                .toList();

        return new OrderResponse(
                order.getId(),
                items,
                order.getTotalAmount(),
                order.getStatus().name(),
                order.getCreatedAt()
        );
    }
}