package com.example.POC.exception;

import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    public record ErrorResponse(

            boolean success,

            String errorCode,

            String message,

            Instant timestamp
    ) {
    }

    @ExceptionHandler(ReportParsingException.class)
    public ResponseEntity<ErrorResponse>
    handleParsingException(
            ReportParsingException exception
    ) {

        return buildResponse(

                HttpStatus.UNPROCESSABLE_ENTITY,

                "FILE-001",

                exception.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse>
    handleInvalidArgument(
            IllegalArgumentException exception
    ) {

        return buildResponse(

                HttpStatus.BAD_REQUEST,

                "GEN-001",

                exception.getMessage()
        );
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse>
    handleFileSizeException(
            MaxUploadSizeExceededException exception
    ) {

        return buildResponse(

                HttpStatus.PAYLOAD_TOO_LARGE,

                "FILE-002",

                "Report exceeds the permitted file size"
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse>
    handleUnexpectedException(
            Exception exception
    ) {

        log.error(
                "Unexpected settlement processing error",
                exception
        );

        return buildResponse(

                HttpStatus.INTERNAL_SERVER_ERROR,

                "GEN-500",

                "An unexpected error occurred"
        );
    }

    private ResponseEntity<ErrorResponse> buildResponse(

            HttpStatus status,

            String errorCode,

            String message
    ) {

        return ResponseEntity.status(status)
                .body(
                        new ErrorResponse(

                                false,

                                errorCode,

                                message,

                                Instant.now()
                        )
                );
    }
}