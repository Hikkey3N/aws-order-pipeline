package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderStatus;
import com.orderpipeline.repository.OrderRepository;
import com.orderpipeline.service.OrderService;
import com.orderpipeline.util.DynamoDbClientProvider;
import com.orderpipeline.util.SnsClientProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.util.ArrayList;
import java.util.List;

public class ProcessOrderHandler implements RequestHandler<SQSEvent, SQSBatchResponse> {

    private static final Logger log = LoggerFactory.getLogger(ProcessOrderHandler.class);

    private final OrderRepository orderRepository;
    private final OrderService    orderService;
    private final SnsClient       snsClient;
    private final ObjectMapper    mapper;
    private final String          snsTopicArn;

    // Used by Lambda runtime
    public ProcessOrderHandler() {
        this(new OrderRepository(
                DynamoDbClientProvider.getClient(),
                System.getenv("ORDERS_TABLE"),
                new ObjectMapper()),
             new OrderService(),
             SnsClientProvider.getClient(),
             new ObjectMapper(),
             System.getenv("SNS_TOPIC_ARN"));
    }

    // Used by tests (constructor injection)
    ProcessOrderHandler(OrderRepository orderRepository, OrderService orderService,
                        SnsClient snsClient, ObjectMapper mapper, String snsTopicArn) {
        this.orderRepository = orderRepository;
        this.orderService    = orderService;
        this.snsClient       = snsClient;
        this.mapper          = mapper;
        this.snsTopicArn     = snsTopicArn;
    }

    @Override
    public SQSBatchResponse handleRequest(SQSEvent event, Context context) {
        var failures = new ArrayList<SQSBatchResponse.BatchItemFailure>();

        for (var message : event.getRecords()) {
            try {
                processMessage(message);
            } catch (Exception e) {
                log.error("Failed to process message {}: {}", message.getMessageId(), e.getMessage(), e);
                // Report this message as failed so SQS retries it (or sends to DLQ)
                failures.add(SQSBatchResponse.BatchItemFailure.builder()
                        .withItemIdentifier(message.getMessageId())
                        .build());
            }
        }

        log.info("Processed {}/{} messages successfully",
                event.getRecords().size() - failures.size(), event.getRecords().size());

        return SQSBatchResponse.builder()
                .withBatchItemFailures(failures)
                .build();
    }

    private void processMessage(SQSEvent.SQSMessage message) throws Exception {
        var order = mapper.readValue(message.getBody(), Order.class);
        log.info("Processing order {} for customer {}", order.getOrderId(), order.getCustomerId());

        // Persist with PROCESSING status first
        order.setStatus(OrderStatus.PROCESSING);
        orderRepository.save(order);

        // Re-validate and confirm
        var validation = orderService.validate(order);
        if (validation.valid()) {
            orderRepository.updateStatus(order.getOrderId(), OrderStatus.CONFIRMED, null);
            publishNotification(order.getOrderId(), order.getCustomerId(), OrderStatus.CONFIRMED, null);
            log.info("Order {} confirmed, total: €{}", order.getOrderId(), order.getTotalAmount());
        } else {
            var reason = String.join("; ", validation.errors());
            orderRepository.updateStatus(order.getOrderId(), OrderStatus.FAILED, reason);
            publishNotification(order.getOrderId(), order.getCustomerId(), OrderStatus.FAILED, reason);
            log.warn("Order {} failed validation: {}", order.getOrderId(), reason);
        }
    }

    private void publishNotification(String orderId, String customerId,
                                     OrderStatus status, String reason) {
        var subject = String.format("Order %s — %s", orderId, status.name());
        var messageBody = reason != null
                ? String.format("Customer: %s%nOrder: %s%nStatus: %s%nReason: %s",
                                customerId, orderId, status, reason)
                : String.format("Customer: %s%nOrder: %s%nStatus: %s",
                                customerId, orderId, status);

        snsClient.publish(PublishRequest.builder()
                .topicArn(snsTopicArn)
                .subject(subject)
                .message(messageBody)
                .build());
    }
}
