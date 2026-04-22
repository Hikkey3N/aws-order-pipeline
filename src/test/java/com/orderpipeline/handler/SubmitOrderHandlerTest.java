package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SubmitOrderHandler")
class SubmitOrderHandlerTest {

    @Mock private SqsClient sqsClient;

    private SubmitOrderHandler handler;

    @BeforeEach
    void setUp() {
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(SendMessageResponse.builder().messageId("msg-1").build());

        handler = new SubmitOrderHandler(sqsClient, new OrderService(),
                                         new ObjectMapper(), "https://sqs.test/queue");
    }

    @Test
    @DisplayName("valid order returns 202 and enqueues message")
    void validOrder_returns202_andEnqueuesMessage() {
        var event = eventWithBody("""
                {
                  "customerId": "cust-001",
                  "items": [
                    {"productId": "p1", "productName": "Laptop", "quantity": 1, "unitPrice": 999.99}
                  ]
                }
                """);

        var response = handler.handleRequest(event, null);

        assertEquals(202, response.getStatusCode());

        var captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient, times(1)).sendMessage((SendMessageRequest) captor.capture());
        assertEquals("https://sqs.test/queue", captor.getValue().queueUrl());
        assertTrue(captor.getValue().messageBody().contains("cust-001"));
    }

    @Test
    @DisplayName("missing customerId returns 400")
    void missingCustomerId_returns400() {
        var event = eventWithBody("""
                {"items": [{"productId": "p1", "quantity": 1, "unitPrice": 10.0}]}
                """);

        var response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("customerId"));
        verify(sqsClient, never()).sendMessage(any(SendMessageRequest.class));
    }

    @Test
    @DisplayName("empty items list returns 400")
    void emptyItems_returns400() {
        var event = eventWithBody("""
                {"customerId": "cust-001", "items": []}
                """);

        var response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getBody().contains("items"));
    }

    @Test
    @DisplayName("malformed JSON returns 400")
    void malformedJson_returns400() {
        var event = eventWithBody("not-json-at-all");

        var response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
        verify(sqsClient, never()).sendMessage(any(SendMessageRequest.class));
    }

    @Test
    @DisplayName("null body returns 400")
    void nullBody_returns400() {
        var event = new APIGatewayProxyRequestEvent();

        var response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
    }

    @Test
    @DisplayName("SQS failure returns 500")
    void sqsFailure_returns500() {
        when(sqsClient.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(new RuntimeException("SQS unavailable"));

        var event = eventWithBody("""
                {
                  "customerId": "cust-001",
                  "items": [{"productId": "p1", "quantity": 1, "unitPrice": 10.0}]
                }
                """);

        var response = handler.handleRequest(event, null);

        assertEquals(500, response.getStatusCode());
    }

    @Test
    @DisplayName("response body contains orderId and totalAmount")
    void responseBody_containsOrderIdAndTotal() throws Exception {
        var event = eventWithBody("""
                {
                  "customerId": "cust-002",
                  "items": [
                    {"productId": "p1", "quantity": 2, "unitPrice": 50.0}
                  ]
                }
                """);

        var response = handler.handleRequest(event, null);
        var body = new ObjectMapper().readTree(response.getBody());

        assertNotNull(body.get("orderId"));
        assertEquals(100.0, body.get("totalAmount").asDouble(), 0.001);
    }

    private APIGatewayProxyRequestEvent eventWithBody(String body) {
        return new APIGatewayProxyRequestEvent().withBody(body);
    }
}
