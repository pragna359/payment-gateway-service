package com.paymentgateway.domain;

public enum PaymentStatus {
    CREATED,
    PENDING,
    PAID,
    FAILED;

    public boolean canTransitionTo(PaymentStatus next) {
        if (this == next) {
            return true;
        }
        return switch (this) {
            case CREATED -> next == PENDING || next == FAILED;
            case PENDING -> next == PAID || next == FAILED;
            case PAID, FAILED -> false;
        };
    }

    public boolean isTerminal() {
        return this == PAID || this == FAILED;
    }
}
