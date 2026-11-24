package com.observe.demo;

import java.util.concurrent.ThreadLocalRandom;

public class Loop {

    public static void main(String[] args) {
        long t = 0;
        for (int i = 0; i < 10_000_000; i++) {
            int randomNum = ThreadLocalRandom.current().nextInt(0, 10 + 1);
            int r = new Loop().go(randomNum);
            if (r > 300)
                t += r;
        }
        System.out.println(t);
    }

    int go(int s) {
        int[] a = new int[19];
        for (int i = 0; i < 10; i++)
            for (int j = 0; j < 10; j++)
                a[i + j] = f1(i, j) + s;
        return sum(a);
    }

    int f1(int a, int b) {
        return a + b;
    }

    int sum(int[] a) {
        int s = 0;
        for (int i : a) s += i;
        return s;
    }
}
