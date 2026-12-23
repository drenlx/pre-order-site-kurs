package ru.forma.preorder.exception;

import java.util.Map;

public class ApiException extends RuntimeException {
    private final int status;
    private final String error;
    private final Map<String, String> details;

    public ApiException(int status, String error, String message, Map<String, String> details) {
        super(message);
        this.status = status;
        this.error = error;
        this.details = details;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(400, "Bad Request", message, null);
    }

    public static ApiException validation(String message, Map<String, String> details) {
        return new ApiException(400, "Bad Request", message, details);
    }

    public static ApiException unauthorized(String message) {
        return new ApiException(401, "Unauthorized", message, null);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(403, "Forbidden", message, null);
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, "Not Found", message, null);
    }

    public static ApiException conflict(String message) {
        return new ApiException(409, "Conflict", message, null);
    }

    public int getStatus() { return status; }
    public String getError() { return error; }
    public Map<String, String> getDetails() { return details; }
}
