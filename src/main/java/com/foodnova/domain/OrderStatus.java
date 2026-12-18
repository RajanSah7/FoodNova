package com.foodnova.domain;

public enum OrderStatus {
    PLACED, COOKING, READY, DELAYED, COLLECTED, CANCELLED, NO_SHOW;

    public boolean isOpen() {
        return this == PLACED || this == COOKING || this == READY || this == DELAYED;
    }
}
