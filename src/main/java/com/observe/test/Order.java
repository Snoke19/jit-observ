package com.observe.test;

public class Order {

    private final long id;
    private final double basePrice;
    private final String category;

    public Order(long id, double basePrice, String category) {
        this.id = id;
        this.basePrice = basePrice;
        this.category = category;
    }

    public long getId() {
        return id;
    }

    public double getBasePrice() {
        return basePrice;
    }

    public String getCategory() {
        return category;
    }
}