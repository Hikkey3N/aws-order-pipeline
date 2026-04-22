package com.orderpipeline.util;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

public final class SqsClientProvider {

    private static SqsClient instance;

    private SqsClientProvider() {}

    public static SqsClient getClient() {
        if (instance == null) {
            instance = SqsClient.builder()
                    .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "eu-west-3")))
                    .build();
        }
        return instance;
    }
}
