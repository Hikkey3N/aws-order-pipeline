package com.orderpipeline.util;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

public final class SnsClientProvider {

    private static SnsClient instance;

    private SnsClientProvider() {}

    public static SnsClient getClient() {
        if (instance == null) {
            instance = SnsClient.builder()
                    .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "eu-west-3")))
                    .build();
        }
        return instance;
    }
}
