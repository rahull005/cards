package com.example.POC.exception;

public class ReportParsingException
        extends RuntimeException {

    public ReportParsingException(String message) {

        super(message);
    }

    public ReportParsingException(
            String message,
            Throwable cause
    ) {

        super(message, cause);
    }
}