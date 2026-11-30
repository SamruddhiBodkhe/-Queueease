package com.queueease.service;

import com.queueease.web.error.ApiException;
import org.springframework.http.HttpStatus;

public final class Errors {

    private Errors() {
    }

    public static ApiException notFound(String message) {
        return ApiException.of(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static ApiException forbidden(String message) {
        return ApiException.of(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static ApiException badRequest(String code, String message) {
        return ApiException.of(HttpStatus.BAD_REQUEST, code, message);
    }

    public static ApiException conflict(String code, String message) {
        return ApiException.of(HttpStatus.CONFLICT, code, message);
    }
}
