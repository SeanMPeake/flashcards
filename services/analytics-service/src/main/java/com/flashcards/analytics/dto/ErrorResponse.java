package com.flashcards.analytics.dto;

// The {status, message} body every service (and the gateway) uses for errors, so
// the frontend can read any error the same way.
public class ErrorResponse {

    private int status;
    private String message;

    public ErrorResponse(int status, String message) {
        this.status = status;
        this.message = message;
    }

    public int getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
