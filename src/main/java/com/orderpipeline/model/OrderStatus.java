package com.orderpipeline.model;

public enum OrderStatus {
    PENDING,      // submitted, waiting in SQS
    PROCESSING,   // picked up by processor Lambda
    CONFIRMED,    // validated and persisted successfully
    FAILED        // validation failed or processing error
}
