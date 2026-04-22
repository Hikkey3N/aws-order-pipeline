package com.orderpipeline.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Order {

    private String      orderId;
    private String      customerId;
    private List<OrderItem> items;
    private double      totalAmount;
    private OrderStatus status;
    private String      notes;
    private String      createdAt;
    private String      updatedAt;
    private String      failureReason;

    public Order() {}

    // ── Getters ───────────────────────────────────────────────────────────────
    public String          getOrderId()      { return orderId; }
    public String          getCustomerId()   { return customerId; }
    public List<OrderItem> getItems()        { return items; }
    public double          getTotalAmount()  { return totalAmount; }
    public OrderStatus     getStatus()       { return status; }
    public String          getNotes()        { return notes; }
    public String          getCreatedAt()    { return createdAt; }
    public String          getUpdatedAt()    { return updatedAt; }
    public String          getFailureReason(){ return failureReason; }

    // ── Setters ───────────────────────────────────────────────────────────────
    public void setOrderId(String orderId)           { this.orderId = orderId; }
    public void setCustomerId(String customerId)     { this.customerId = customerId; }
    public void setItems(List<OrderItem> items)      { this.items = items; }
    public void setTotalAmount(double totalAmount)   { this.totalAmount = totalAmount; }
    public void setStatus(OrderStatus status)        { this.status = status; }
    public void setNotes(String notes)               { this.notes = notes; }
    public void setCreatedAt(String createdAt)       { this.createdAt = createdAt; }
    public void setUpdatedAt(String updatedAt)       { this.updatedAt = updatedAt; }
    public void setFailureReason(String reason)      { this.failureReason = reason; }
}
