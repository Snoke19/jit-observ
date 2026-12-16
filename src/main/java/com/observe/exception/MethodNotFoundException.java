package com.observe.exception;

public class MethodNotFoundException extends RuntimeException {

    public MethodNotFoundException(String methodId) {
        super("Method not found: " + methodId);
    }
}
