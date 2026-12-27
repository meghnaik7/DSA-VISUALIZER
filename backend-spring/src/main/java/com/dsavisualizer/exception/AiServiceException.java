package com.dsavisualizer.exception;

import lombok.Getter;

import org.springframework.http.HttpStatus;

/** The Node AI service failed or could not be reached. */
@Getter
public class AiServiceException extends RuntimeException {

    /** Status returned to the frontend. */
    private final HttpStatus status;
    private final String code;

    public AiServiceException(HttpStatus status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }
}
