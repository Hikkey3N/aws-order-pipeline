package com.orderpipeline.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.repository.OrderRepository;
import com.orderpipeline.util.ApiGatewayResponse;
import com.orderpipeline.util.DynamoDbClientProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GetOrderStatusHandler
        implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final Logger log = LoggerFactory.getLogger(GetOrderStatusHandler.class);

    private final OrderRepository orderRepository;

    // Used by Lambda runtime
    public GetOrderStatusHandler() {
        this(new OrderRepository(
                DynamoDbClientProvider.getClient(),
                System.getenv("ORDERS_TABLE"),
                new ObjectMapper()));
    }

    // Used by tests
    GetOrderStatusHandler(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent event,
                                                      Context context) {
        var params  = event.getPathParameters();
        var orderId = params != null ? params.get("orderId") : null;

        if (orderId == null || orderId.isBlank()) {
            return ApiGatewayResponse.badRequest("Missing path parameter: orderId");
        }

        var orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isEmpty()) {
            log.info("Order {} not found", orderId);
            return ApiGatewayResponse.notFound("Order not found: " + orderId);
        }

        log.info("Returning status for order {}", orderId);
        return ApiGatewayResponse.ok(orderOpt.get());
    }
}
