package com.ecommerce.service;

import com.ecommerce.dto.request.OrderItemRequest;
import com.ecommerce.dto.request.PlaceOrderRequest;
import com.ecommerce.dto.request.UpdateStatusRequest;
import com.ecommerce.dto.response.OrderItemResponse;
import com.ecommerce.dto.response.OrderResponse;
import com.ecommerce.entity.*;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ForbiddenException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CustomerRepository;
import com.ecommerce.repository.OrderRepository;
import com.ecommerce.repository.ProductRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository, ProductRepository productRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public OrderResponse placeOrder(String username, PlaceOrderRequest request) {
        Customer customer = customerRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with username: " + username));

        Order order = new Order();
        order.setCustomer(customer);
        order.setStatus(OrderStatus.PENDING);
        order.setOrderDate(LocalDateTime.now());

        List<OrderItem> items = new ArrayList<>();

        for(OrderItemRequest itemRequest : request.getItems()) {
            Product product = productRepository.findById(itemRequest.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + itemRequest.getProductId()));

            if (!product.isActive()) {
                throw new BadRequestException(
                        "Product '" + product.getName() + "' is no longer available");
            }

            if(product.getStockQuantity() < itemRequest.getQuantity()) {
                throw new BadRequestException(
                        "Insufficient stock for product: " + product.getName() +
                        ". Available: " + product.getStockQuantity() +
                        ", Requested: " + itemRequest.getQuantity());
            }

            //deduct stock
            product.setStockQuantity(product.getStockQuantity() - itemRequest.getQuantity());
            productRepository.save(product);

            //build order item with price snapshot
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(itemRequest.getQuantity());
            item.setUnitPrice(product.getPrice());

            items.add(item);
        }

        order.setOrderItems(items);

        //calculate total - never from request body
        BigDecimal total = items.stream()
                        .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

        order.setTotalAmount(total);

        return toResponse(orderRepository.save(order));
    }

    //currently only ADMIN can access
    public OrderResponse getById(Long orderId, String username, String role) {
        Order order = findOrThrow(orderId);
        if(!role.equals("ROLE_ADMIN")) {
            verifyOwnership(order , username);
        }
        return toResponse(order);
    }

    public List<OrderResponse> getMyOrders(String username) {
        Customer customer = customerRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with username: " + username));

        return orderRepository.findByCustomerCustomerId(customer.getCustomerId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // this is totally ADMIN based endpoint
    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus) {
        Order order = findOrThrow(orderId);

        OrderStatus current = order.getStatus();

        //FROZEN STATES - Nothing can change these
        if(current == OrderStatus.DELIVERED || current == OrderStatus.CANCELLED) {
            throw new BadRequestException("Order is already " + current.name().toLowerCase() + " and cannot be modified");
        }

        //cancellation is handled separately
        if(newStatus == OrderStatus.CANCELLED) {
            throw new BadRequestException("Use the cancel endpoint to cancel an order");
        }

        //enforce forward-only transitions using enum ordinal
        if(newStatus.ordinal() != current.ordinal() + 1) {
            throw new BadRequestException(
                    "Invalid status transition from " + current.name() + " to " + newStatus.name() +
                    ". Expected next status: " + nextStatus(current));
        }

        order.setStatus(newStatus);
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId, String username) {
        Order order = findOrThrow(orderId);

        verifyOwnership(order, username);
        OrderStatus current = order.getStatus();

        if(current != OrderStatus.PENDING && current != OrderStatus.CONFIRMED) {
            throw new BadRequestException(
                    "Order cannot be cancelled - current state is " + current.name() +
                    ". Only PENDING or CONFIRMED orders can be cancelled");
        }

        //restore stock for every item
        for(OrderItem item : order.getOrderItems()) {
            Product product = item.getProduct();
            product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
            productRepository.save(product);
        }

        order.setStatus(OrderStatus.CANCELLED);
        return toResponse(orderRepository.save(order));
    }



    // ---- helper function ----
    private void verifyOwnership(Order order, String username) {
        if(!order.getCustomer().getUsername().equals(username)) {
            throw new ForbiddenException("You do not have access to this order");
        }
    }

    private String nextStatus(OrderStatus current) {
        return switch (current) {
            case PENDING -> "CONFIRMED";
            case CONFIRMED -> "SHIPPED";
            case SHIPPED -> "DELIVERED";
            default -> "N/A";
        };
    }

    public Order findOrThrow(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id: " + orderId));
    }

    private OrderResponse toResponse(Order o) {
        List<OrderItemResponse> itemResponse = o.getOrderItems().stream()
                .map(i -> new OrderItemResponse(
                        i.getOrderItemId(),
                        i.getProduct().getProductId(),
                        i.getProduct().getName(),
                        i.getQuantity(),
                        i.getUnitPrice(),
                        i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()))
                ))
                .toList();

        return new OrderResponse(
                o.getOrderId(),
                o.getCustomer().getUsername(),
                o.getStatus(),
                o.getOrderDate(),
                o.getTotalAmount(),
                itemResponse);
    }
}

