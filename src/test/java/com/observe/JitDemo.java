package com.observe;

public class JitDemo {

    // ---- Case 1: simple hot method (C1 + C2 compile) ----
    static int sumRange(int n) {
        int s = 0;
        for (int i = 0; i < n; i++) s += i;
        return s;
    }

    // ---- Case 2: small helper -> inlining candidate ----
    static int twice(int x) {
        return x * 2;
    }

    // ---- Case 3: uncommon trap / deoptimization ----
    // Initially always called with n > 0, so JIT assumes the branch
    // and inserts an uncommon trap for n <= 0. Later we break the assumption.
    static int positiveOnly(int n) {
        if (n <= 0) {
            throw new IllegalArgumentException("boom"); // never hit during warmup
        }
        return n * 3;
    }

    // ---- Case 4: OSR (On-Stack Replacement) ----
    // Long-running loop inside one invocation triggers OSR compile.
    static long longLoop(int iters) {
        long acc = 0;
        for (int i = 0; i < iters; i++) {
            acc += (i * 31L) ^ (i >>> 1);
        }
        return acc;
    }

    static double totalArea(Shape[] shapes) {
        double t = 0;
        for (Shape s : shapes) t += s.area(); // call site sees 3 types -> megamorphic
        return t;
    }

    // ---- Case 6: escape analysis (object should be scalar-replaced) ----
    static int noEscape(int x) {
        int[] tmp = new int[]{x, x + 1, x + 2};
        return tmp[0] + tmp[1] + tmp[2];
    }

    // ---- Case 7: boxing -> scalar replacement of Integer (sometimes) ----
    static int boxing(int n) {
        Integer a = n;
        Integer b = n + 1;
        return a + b;
    }

    public static void main(String[] args) throws Exception {
        long sink = 0;

        // Warmup: hit sumRange/twice/noEscape/boxing heavily
        for (int i = 0; i < 200_000; i++) {
            sink += twice(sumRange(i % 1000));
            sink += noEscape(i);
            sink += boxing(i);
        }

        // Case 3 warmup: only positive inputs
        for (int i = 1; i <= 200_000; i++) {
            sink += positiveOnly(i % 100);
        }
        // Now break the assumption -> uncommon trap + deoptimization
        try {
            positiveOnly(0);
        } catch (IllegalArgumentException ignored) { /* expected */ }

        // Case 4: OSR - one huge call
        sink += longLoop(50_000_000);

        // Case 5: shape array, initially monomorphic, then polymorphic
        Shape[] shapes = new Shape[3000];
        for (int i = 0; i < shapes.length; i++) {
            // warm with circles first
            shapes[i] = new Circle(i + 1);
        }
        for (int i = 0; i < 100_000; i++) sink += (long) totalArea(shapes);

        // introduce 2nd type -> bimorphic deopt/recompile
        for (int i = 0; i < shapes.length; i += 2) shapes[i] = new Square(i + 1);
        for (int i = 0; i < 100_000; i++) sink += (long) totalArea(shapes);

        // introduce 3rd type -> megamorphic
        for (int i = 0; i < shapes.length; i += 3) shapes[i] = new Triangle(i + 1, i + 2);
        for (int i = 0; i < 100_000; i++) sink += (long) totalArea(shapes);

        System.out.println(sink);
    }

    // ---- Case 5: polymorphic call site -> bimorphic / megamorphic ----
    interface Shape {
        double area();
    }

    static class Circle implements Shape {
        double r;

        Circle(double r) {
            this.r = r;
        }

        public double area() {
            return Math.PI * r * r;
        }
    }

    static class Square implements Shape {
        double s;

        Square(double s) {
            this.s = s;
        }

        public double area() {
            return s * s;
        }
    }

    static class Triangle implements Shape {
        double b, h;

        Triangle(double b, double h) {
            this.b = b;
            this.h = h;
        }

        public double area() {
            return 0.5 * b * h;
        }
    }
}