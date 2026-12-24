package com.sanvimasale.store.catalog.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class CatalogException extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final Map<String, String> errors;

    public CatalogException(HttpStatus status, String title, String message) {
        this(status, title, message, Map.of());
    }

    public CatalogException(HttpStatus status, String title, String message, Map<String, String> errors) {
        super(message);
        this.status = status;
        this.title = title;
        this.errors = errors;
    }

    public HttpStatus getStatus() { return status; }
    public String getTitle() { return title; }
    public Map<String, String> getErrors() { return errors; }
}
