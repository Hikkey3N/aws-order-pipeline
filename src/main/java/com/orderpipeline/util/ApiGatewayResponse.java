package com.orderpipeline.util;

import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

public final class ApiGatewayResponse {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, String> CORS_HEADERS = Map.of(
            "Content-Type", "application/json",
            "Access-Control-Allow-Origin", "*"
    );

    private ApiGatewayResponse() {}

    public static APIGatewayProxyResponseEvent ok(Object body) {
        return build(200, body);
    }

    public static APIGatewayProxyResponseEvent accepted(Object body) {
        return build(202, body);
    }

    public static APIGatewayProxyResponseEvent created(Object body) {
        return build(201, body);
    }

    public static APIGatewayProxyResponseEvent badRequest(String message) {
        return build(400, Map.of("error", message));
    }

    public static APIGatewayProxyResponseEvent notFound(String message) {
        return build(404, Map.of("error", message));
    }

    public static APIGatewayProxyResponseEvent internalError(String message) {
        return build(500, Map.of("error", message));
    }

    private static APIGatewayProxyResponseEvent build(int statusCode, Object body) {
        try {
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(statusCode)
                    .withHeaders(CORS_HEADERS)
                    .withBody(MAPPER.writeValueAsString(body));
        } catch (Exception e) {
            return new APIGatewayProxyResponseEvent()
                    .withStatusCode(500)
                    .withHeaders(CORS_HEADERS)
                    .withBody("{\"error\":\"serialization error\"}");
        }
    }
}
