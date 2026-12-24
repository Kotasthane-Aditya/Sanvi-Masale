package com.sanvimasale.store.fulfilment;

import org.springframework.http.HttpStatus;

public class FulfilmentException extends RuntimeException {

    private final HttpStatus status;

    public FulfilmentException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
