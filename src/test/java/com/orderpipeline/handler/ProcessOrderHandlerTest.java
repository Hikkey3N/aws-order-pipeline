package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderItem;
import com.orderpipeline.model.OrderStatus;
import com.orderpipeline.repository.OrderRepository;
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
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ProcessOrderHandler")
class ProcessOrderHandlerTest {

    @Mock private OrderRepository orderRepository;
    @Mock private SnsClient       snsClient;

    private final ObjectMapper mapper = new ObjectMapper();
    private ProcessOrderHandler handler;

    @BeforeEach
    void setUp() {
        when(snsClient.publish(any(PublishRequest.class)))
                .thenReturn(PublishResponse.builder().messageId("sns-1").build());

        handler = new ProcessOrderHandler(
                orderRepository,
                new OrderService(),
                snsClient,
                mapper,
                "arn:aws:sns:eu-west-3:123:order-notifications-test"
        );
    }

    @Test
    @DisplayName("valid order is saved as PROCESSING then updated to CONFIRMED")
    void validOrder_savedProcessing_thenConfirmed() throws Exception {
        var event = buildSqsEvent(buildValidOrder("ord-1", "cust-1"));

        var result = handler.handleRequest(event, null);

        assertTrue(result.getBatchItemFailures().isEmpty());

        var orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(orderCaptor.capture());
        assertEquals(OrderStatus.PROCESSING, orderCaptor.getValue().getStatus());

        verify(orderRepository).updateStatus("ord-1", OrderStatus.CONFIRMED, null);
    }

    @Test
    @DisplayName("valid order triggers SNS notification")
    void validOrder_publishesConfirmedNotificationToSns() throws Exception {
        var event = buildSqsEvent(buildValidOrder("ord-2", "cust-2"));

        handler.handleRequest(event, null);

        var captor = ArgumentCaptor.forClass(PublishRequest.class);
        verify(snsClient).publish(captor.capture());
        assertTrue(captor.getValue().subject().contains("CONFIRMED"));
        assertTrue(captor.getValue().message().contains("cust-2"));
    }

    @Test
    @DisplayName("invalid order in message is updated to FAILED with reason")
    void invalidOrder_updatedToFailed_withReason() throws Exception {
        var badOrder = new Order();
        badOrder.setOrderId("ord-3");
        badOrder.setCustomerId(null);  // missing — will fail validation
        badOrder.setItems(List.of(new OrderItem("p1", "Widget", 1, 10.0)));

        var event = buildSqsEvent(badOrder);

        handler.handleRequest(event, null);

        verify(orderRepository).updateStatus(eq("ord-3"), eq(OrderStatus.FAILED), contains("customerId"));
    }

    @Test
    @DisplayName("multiple messages in batch are all processed")
    void batchOfMessages_allProcessed() throws Exception {
        var sqsEvent = new SQSEvent();
        sqsEvent.setRecords(List.of(
                buildMessage(buildValidOrder("ord-4", "cust-4")),
                buildMessage(buildValidOrder("ord-5", "cust-5")),
                buildMessage(buildValidOrder("ord-6", "cust-6"))
        ));

        var result = handler.handleRequest(sqsEvent, null);

        assertTrue(result.getBatchItemFailures().isEmpty());
        verify(orderRepository, times(3)).save(any());
        verify(orderRepository, times(3)).updateStatus(any(), eq(OrderStatus.CONFIRMED), isNull());
    }

    @Test
    @DisplayName("message with malformed JSON is reported as batch failure")
    void malformedJson_reportedAsBatchFailure() {
        var sqsEvent = new SQSEvent();
        var message  = new SQSEvent.SQSMessage();
        message.setMessageId("bad-msg-1");
        message.setBody("not valid json {{{");
        sqsEvent.setRecords(List.of(message));

        var result = handler.handleRequest(sqsEvent, null);

        assertEquals(1, result.getBatchItemFailures().size());
        assertEquals("bad-msg-1", result.getBatchItemFailures().get(0).getItemIdentifier());
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("DynamoDB failure is reported as batch failure so SQS retries")
    void dynamoDbFailure_reportedAsBatchFailure() throws Exception {
        doThrow(new RuntimeException("DynamoDB unreachable"))
                .when(orderRepository).save(any());

        var event = buildSqsEvent(buildValidOrder("ord-7", "cust-7"));

        var result = handler.handleRequest(event, null);

        assertEquals(1, result.getBatchItemFailures().size());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order buildValidOrder(String orderId, String customerId) {
        var order = new Order();
        order.setOrderId(orderId);
        order.setCustomerId(customerId);
        order.setItems(List.of(new OrderItem("p1", "Laptop", 1, 999.99)));
        order.setTotalAmount(999.99);
        order.setStatus(OrderStatus.PENDING);
        order.setCreatedAt("2024-01-01T00:00:00Z");
        order.setUpdatedAt("2024-01-01T00:00:00Z");
        return order;
    }

    private SQSEvent.SQSMessage buildMessage(Order order) throws Exception {
        var msg = new SQSEvent.SQSMessage();
        msg.setMessageId("msg-" + order.getOrderId());
        msg.setBody(mapper.writeValueAsString(order));
        return msg;
    }

    private SQSEvent buildSqsEvent(Order order) throws Exception {
        var event = new SQSEvent();
        event.setRecords(List.of(buildMessage(order)));
        return event;
    }
}
