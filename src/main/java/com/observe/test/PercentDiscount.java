package com.observe.test;

public class PercentDiscount implements DiscountStrategy {

    private final double rate;

    public PercentDiscount(double rate) {
        this.rate = rate;
    }

    @Override
    public double apply(double basePrice) {
        return basePrice * rate;
    }
}