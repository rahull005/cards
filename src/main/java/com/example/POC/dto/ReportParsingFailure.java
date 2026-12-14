package com.example.POC.dto;

public record ReportParsingFailure(

        int reportSequence,

        String reportId,

        String sre,

        String currency,

        String errorCode,

        String message

) {
}