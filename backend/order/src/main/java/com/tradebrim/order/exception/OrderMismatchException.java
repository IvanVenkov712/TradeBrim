package com.tradebrim.order.exception;

public class OrderMismatchException extends RuntimeException {
    public OrderMismatchException(String message) {
        super(message);
    }
}
