package com.observe.test;

public class PriceCalculator {

    private final DiscountStrategy strategy;

    public PriceCalculator(DiscountStrategy strategy) {
        this.strategy = strategy;
    }

    public double calculate(Order order) {
        double base = order.getBasePrice();
        double discount = strategy.apply(base);
        double taxable = base - discount;

        if (order.getId() % 1_000_000 == 0) {
            taxable = taxable * 0.99;
        }

        double tax = calculateTax(taxable);
        return taxable + tax;
    }

    private double calculateTax(double amount) {
        double rate;

        if (amount < 100) {
            rate = 0.10;
        } else if (amount < 500) {
            rate = 0.15;
        } else if (amount < 1000) {
            rate = 0.18;
        } else if (amount < 5000) {
            rate = 0.20;
        } else {
            rate = 0.22;
        }

        double adjust = 0;

        switch ((int) (amount % 7)) {
            case 0:
                adjust = 0.001;
                break;
            case 1:
                adjust = 0.002;
                break;
            case 2:
                adjust = 0.003;
                break;
            case 3:
                adjust = 0.004;
                break;
            case 4:
                adjust = 0.005;
                break;
            case 5:
                adjust = 0.006;
                break;
            case 6:
                adjust = 0.007;
                break;
            default:
                adjust = 0;
                break;
        }

        double factor = 1.0 + adjust;
        double result = amount * rate * factor;

        if (result < 0) {
            result = 0;
        }

        if (result > amount) {
            result = amount * 0.25;
        }

        return result;
    }
}