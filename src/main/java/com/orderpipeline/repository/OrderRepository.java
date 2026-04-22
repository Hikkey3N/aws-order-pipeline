package com.orderpipeline.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpipeline.model.Order;
import com.orderpipeline.model.OrderStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class OrderRepository {

    private static final Logger log = LoggerFactory.getLogger(OrderRepository.class);

    private final DynamoDbClient dynamoDb;
    private final String         tableName;
    private final ObjectMapper   mapper;

    public OrderRepository(DynamoDbClient dynamoDb, String tableName, ObjectMapper mapper) {
        this.dynamoDb  = dynamoDb;
        this.tableName = tableName;
        this.mapper    = mapper;
    }

    public void save(Order order) {
        try {
            var itemsJson = mapper.writeValueAsString(order.getItems());
            Map<String, AttributeValue> item = new HashMap<>();
            item.put("orderId",      s(order.getOrderId()));
            item.put("customerId",   s(order.getCustomerId()));
            item.put("status",       s(order.getStatus().name()));
            item.put("totalAmount",  n(String.valueOf(order.getTotalAmount())));
            item.put("itemsJson",    s(itemsJson));
            item.put("createdAt",    s(order.getCreatedAt()));
            item.put("updatedAt",    s(order.getUpdatedAt()));
            if (order.getNotes() != null) {
                item.put("notes", s(order.getNotes()));
            }

            dynamoDb.putItem(PutItemRequest.builder()
                    .tableName(tableName)
                    .item(item)
                    .build());

            log.info("Saved order {} with status {}", order.getOrderId(), order.getStatus());
        } catch (Exception e) {
            throw new RuntimeException("Failed to save order " + order.getOrderId(), e);
        }
    }

    public Optional<Order> findById(String orderId) {
        var response = dynamoDb.getItem(GetItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("orderId", s(orderId)))
                .build());

        if (!response.hasItem()) {
            return Optional.empty();
        }
        return Optional.of(mapToOrder(response.item()));
    }

    public void updateStatus(String orderId, OrderStatus status, String failureReason) {
        var now = Instant.now().toString();

        var expressionValues = new HashMap<String, AttributeValue>();
        expressionValues.put(":status",    s(status.name()));
        expressionValues.put(":updatedAt", s(now));

        var updateExpr = "SET #st = :status, updatedAt = :updatedAt";

        if (failureReason != null) {
            expressionValues.put(":reason", s(failureReason));
            updateExpr += ", failureReason = :reason";
        }

        dynamoDb.updateItem(UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("orderId", s(orderId)))
                .updateExpression(updateExpr)
                .expressionAttributeNames(Map.of("#st", "status"))
                .expressionAttributeValues(expressionValues)
                .build());

        log.info("Updated order {} to status {}", orderId, status);
    }

    private Order mapToOrder(Map<String, AttributeValue> item) {
        var order = new Order();
        order.setOrderId(str(item, "orderId"));
        order.setCustomerId(str(item, "customerId"));
        order.setStatus(OrderStatus.valueOf(str(item, "status")));
        order.setCreatedAt(str(item, "createdAt"));
        order.setUpdatedAt(str(item, "updatedAt"));
        order.setNotes(str(item, "notes"));
        order.setFailureReason(str(item, "failureReason"));

        if (item.containsKey("totalAmount")) {
            order.setTotalAmount(Double.parseDouble(item.get("totalAmount").n()));
        }
        if (item.containsKey("itemsJson")) {
            try {
                var itemType = mapper.getTypeFactory()
                        .constructCollectionType(java.util.List.class,
                                com.orderpipeline.model.OrderItem.class);
                order.setItems(mapper.readValue(str(item, "itemsJson"), itemType));
            } catch (Exception e) {
                log.warn("Could not deserialize items for order {}", order.getOrderId());
            }
        }
        return order;
    }

    private static AttributeValue s(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AttributeValue n(String value) {
        return AttributeValue.builder().n(value).build();
    }

    private static String str(Map<String, AttributeValue> item, String key) {
        var val = item.get(key);
        return val != null ? val.s() : null;
    }
}
