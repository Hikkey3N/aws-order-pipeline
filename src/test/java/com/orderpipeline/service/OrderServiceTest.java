package com.orderpipeline.service;

import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("OrderService")
class OrderServiceTest {

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService();
    }

    // ── calculateTotal ────────────────────────────────────────────────────────

    @Test
    @DisplayName("calculateTotal: sums item subtotals correctly")
    void calculateTotal_multipleItems_returnsCorrectSum() {
        var items = List.of(
                new OrderItem("p1", "Laptop", 1, 999.99),
                new OrderItem("p2", "Mouse",  2, 29.99)
        );
        assertEquals(1059.97, service.calculateTotal(items), 0.001);
    }

    @Test
    @DisplayName("calculateTotal: single item returns item subtotal")
    void calculateTotal_singleItem_returnsSubtotal() {
        var items = List.of(new OrderItem("p1", "Keyboard", 3, 79.90));
        assertEquals(239.70, service.calculateTotal(items), 0.001);
    }

    @Test
    @DisplayName("calculateTotal: empty list returns 0.0")
    void calculateTotal_emptyList_returnsZero() {
        assertEquals(0.0, service.calculateTotal(Collections.emptyList()), 0.001);
    }

    // ── validate ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("validate: valid order passes")
    void validate_validOrder_returnsTrue() {
        var order = buildValidOrder();
        var result = service.validate(order);
        assertTrue(result.valid());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    @DisplayName("validate: null customerId fails with descriptive error")
    void validate_nullCustomerId_failsWithError() {
        var order = buildValidOrder();
        order.setCustomerId(null);
        var result = service.validate(order);
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("customerId")));
    }

    @Test
    @DisplayName("validate: blank customerId fails")
    void validate_blankCustomerId_fails() {
        var order = buildValidOrder();
        order.setCustomerId("   ");
        assertFalse(service.validate(order).valid());
    }

    @Test
    @DisplayName("validate: empty items list fails")
    void validate_emptyItems_failsWithError() {
        var order = buildValidOrder();
        order.setItems(Collections.emptyList());
        var result = service.validate(order);
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("items")));
    }

    @Test
    @DisplayName("validate: null items fails")
    void validate_nullItems_fails() {
        var order = buildValidOrder();
        order.setItems(null);
        assertFalse(service.validate(order).valid());
    }

    @Test
    @DisplayName("validate: item with zero quantity fails")
    void validate_zeroQuantity_failsWithIndexedError() {
        var order = buildValidOrder();
        order.setItems(List.of(new OrderItem("p1", "Widget", 0, 10.0)));
        var result = service.validate(order);
        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("quantity")));
    }

    @Test
    @DisplayName("validate: item with negative unit price fails")
    void validate_negativePrice_fails() {
        var order = buildValidOrder();
        order.setItems(List.of(new OrderItem("p1", "Widget", 1, -5.0)));
        assertFalse(service.validate(order).valid());
    }

    // ── prepareForSubmission ──────────────────────────────────────────────────

    @Test
    @DisplayName("prepareForSubmission: sets orderId, status, timestamps and total")
    void prepareForSubmission_setsAllServerFields() {
        var order = buildValidOrder();
        var prepared = service.prepareForSubmission(order);

        assertNotNull(prepared.getOrderId());
        assertFalse(prepared.getOrderId().isBlank());
        assertEquals(com.orderpipeline.model.OrderStatus.PENDING, prepared.getStatus());
        assertNotNull(prepared.getCreatedAt());
        assertNotNull(prepared.getUpdatedAt());
        assertTrue(prepared.getTotalAmount() > 0);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order buildValidOrder() {
        var order = new Order();
        order.setCustomerId("cust-123");
        order.setItems(List.of(
                new OrderItem("p1", "Laptop", 1, 999.99),
                new OrderItem("p2", "Mouse",  2, 29.99)
        ));
        return order;
    }
}
