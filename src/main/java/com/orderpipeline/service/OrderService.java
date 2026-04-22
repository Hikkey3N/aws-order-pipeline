package com.orderpipeline.service;

import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderItem;
import com.orderpipeline.model.OrderStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class OrderService {

    public record ValidationResult(boolean valid, List<String> errors) {
        public static ValidationResult ok() {
            return new ValidationResult(true, List.of());
        }
        public static ValidationResult fail(List<String> errors) {
            return new ValidationResult(false, errors);
        }
    }

    public ValidationResult validate(Order order) {
        var errors = new ArrayList<String>();

        if (order.getCustomerId() == null || order.getCustomerId().isBlank()) {
            errors.add("'customerId' is required");
        }

        if (order.getItems() == null || order.getItems().isEmpty()) {
            errors.add("'items' must contain at least one product");
        } else {
            for (int i = 0; i < order.getItems().size(); i++) {
                var item = order.getItems().get(i);
                if (item.getProductId() == null || item.getProductId().isBlank()) {
                    errors.add("items[" + i + "].productId is required");
                }
                if (item.getQuantity() <= 0) {
                    errors.add("items[" + i + "].quantity must be > 0");
                }
                if (item.getUnitPrice() < 0) {
                    errors.add("items[" + i + "].unitPrice must be >= 0");
                }
            }
        }

        return errors.isEmpty() ? ValidationResult.ok() : ValidationResult.fail(errors);
    }

    public double calculateTotal(List<OrderItem> items) {
        return items.stream()
                .mapToDouble(OrderItem::subtotal)
                .sum();
    }

    public Order prepareForSubmission(Order order) {
        var now = Instant.now().toString();
        order.setOrderId(UUID.randomUUID().toString());
        order.setStatus(OrderStatus.PENDING);
        order.setTotalAmount(calculateTotal(order.getItems()));
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        return order;
    }
}
