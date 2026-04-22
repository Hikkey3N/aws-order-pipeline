package com.orderpipeline.util;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

public final class DynamoDbClientProvider {

    private static DynamoDbClient instance;

    private DynamoDbClientProvider() {}

    public static DynamoDbClient getClient() {
        if (instance == null) {
            instance = DynamoDbClient.builder()
                    .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "eu-west-3")))
                    .build();
        }
        return instance;
    }
}
