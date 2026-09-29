package com.observe.test;

public class FixedDiscount implements DiscountStrategy {

    private final double amount;

    public FixedDiscount(double amount) {
        this.amount = amount;
    }

    @Override
    public double apply(double basePrice) {
        return Math.min(amount, basePrice);
    }
}
