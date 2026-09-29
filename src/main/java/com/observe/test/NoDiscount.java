package com.observe.test;

public class NoDiscount implements DiscountStrategy {

    @Override
    public double apply(double basePrice) {
        return 0.0;
    }
}