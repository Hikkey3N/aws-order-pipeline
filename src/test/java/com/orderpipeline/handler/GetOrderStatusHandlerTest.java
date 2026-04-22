package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderStatus;
import com.orderpipeline.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GetOrderStatusHandler")
class GetOrderStatusHandlerTest {

    @Mock private OrderRepository orderRepository;

    private GetOrderStatusHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GetOrderStatusHandler(orderRepository);
    }

    @Test
    @DisplayName("existing order returns 200 with order details")
    void existingOrder_returns200WithDetails() {
        var order = buildOrder("ord-abc", OrderStatus.CONFIRMED);
        when(orderRepository.findById("ord-abc")).thenReturn(Optional.of(order));

        var response = handler.handleRequest(
                eventWithPathParam("orderId", "ord-abc"), null);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.getBody().contains("ord-abc"));
        assertTrue(response.getBody().contains("CONFIRMED"));
    }

    @Test
    @DisplayName("non-existing order returns 404")
    void nonExistingOrder_returns404() {
        when(orderRepository.findById("ghost-order")).thenReturn(Optional.empty());

        var response = handler.handleRequest(
                eventWithPathParam("orderId", "ghost-order"), null);

        assertEquals(404, response.getStatusCode());
        assertTrue(response.getBody().contains("not found"));
    }

    @Test
    @DisplayName("missing path parameter returns 400")
    void missingPathParam_returns400() {
        var event = new APIGatewayProxyRequestEvent();

        var response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("orderId"));
    }

    @Test
    @DisplayName("PENDING order status is visible in response")
    void pendingOrder_statusIsVisible() {
        var order = buildOrder("ord-pending", OrderStatus.PENDING);
        when(orderRepository.findById("ord-pending")).thenReturn(Optional.of(order));

        var response = handler.handleRequest(
                eventWithPathParam("orderId", "ord-pending"), null);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.getBody().contains("PENDING"));
    }

    @Test
    @DisplayName("response includes CORS headers")
    void response_includesCorsHeaders() {
        var order = buildOrder("ord-cors", OrderStatus.CONFIRMED);
        when(orderRepository.findById("ord-cors")).thenReturn(Optional.of(order));

        var response = handler.handleRequest(
                eventWithPathParam("orderId", "ord-cors"), null);

        assertNotNull(response.getHeaders());
        assertEquals("*", response.getHeaders().get("Access-Control-Allow-Origin"));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order buildOrder(String orderId, OrderStatus status) {
        var order = new Order();
        order.setOrderId(orderId);
        order.setCustomerId("cust-test");
        order.setStatus(status);
        order.setTotalAmount(49.99);
        order.setCreatedAt("2024-06-01T10:00:00Z");
        order.setUpdatedAt("2024-06-01T10:01:00Z");
        return order;
    }

    private APIGatewayProxyRequestEvent eventWithPathParam(String key, String value) {
        return new APIGatewayProxyRequestEvent()
                .withPathParameters(Map.of(key, value));
    }
}
