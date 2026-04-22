package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.model.Order;
import com.orderpipeline.service.OrderService;
import com.orderpipeline.util.ApiGatewayResponse;
import com.orderpipeline.util.SqsClientProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.util.Map;

public class SubmitOrderHandler
        implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final Logger log = LoggerFactory.getLogger(SubmitOrderHandler.class);

    private final SqsClient    sqsClient;
    private final OrderService orderService;
    private final ObjectMapper mapper;
    private final String       queueUrl;

    // Used by Lambda runtime
    public SubmitOrderHandler() {
        this(SqsClientProvider.getClient(),
             new OrderService(),
             new ObjectMapper(),
             System.getenv("ORDERS_QUEUE_URL"));
    }

    // Used by tests (constructor injection)
    SubmitOrderHandler(SqsClient sqsClient, OrderService orderService,
                       ObjectMapper mapper, String queueUrl) {
        this.sqsClient    = sqsClient;
        this.orderService = orderService;
        this.mapper       = mapper;
        this.queueUrl     = queueUrl;
    }

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent event,
                                                      Context context) {
        var body = event.getBody();
        if (body == null || body.isBlank()) {
            return ApiGatewayResponse.badRequest("Request body is required");
        }

        Order order;
        try {
            order = mapper.readValue(body, Order.class);
        } catch (Exception e) {
            log.warn("Invalid JSON body: {}", e.getMessage());
            return ApiGatewayResponse.badRequest("Invalid JSON: " + e.getMessage());
        }

        var validation = orderService.validate(order);
        if (!validation.valid()) {
            return ApiGatewayResponse.badRequest("Validation failed: " + validation.errors());
        }

        order = orderService.prepareForSubmission(order);

        try {
            var messageBody = mapper.writeValueAsString(order);
            sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .messageBody(messageBody)
                    .messageGroupId(order.getCustomerId())   // FIFO ordering per customer
                    .build());
        } catch (Exception e) {
            log.error("Failed to queue order: {}", e.getMessage(), e);
            return ApiGatewayResponse.internalError("Failed to queue order. Please try again.");
        }

        log.info("Queued order {} for customer {}", order.getOrderId(), order.getCustomerId());

        return ApiGatewayResponse.accepted(Map.of(
                "orderId",  order.getOrderId(),
                "status",   order.getStatus().name(),
                "message",  "Order received. Processing will begin shortly.",
                "totalAmount", order.getTotalAmount()
        ));
    }
}
