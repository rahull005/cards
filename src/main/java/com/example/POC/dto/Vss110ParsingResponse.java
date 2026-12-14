package com.example.POC.dto;

import java.util.List;

public record Vss110ParsingResponse(

        String fileName,

        int totalReports,

        int reportsWithData,

        int noDataReports,

        int failedReports,

        List<Vss110Report> reports,

        List<ReportParsingFailure> failures

) {

    public Vss110ParsingResponse {

        reports = List.copyOf(reports);

        failures = List.copyOf(failures);

        if (totalReports != reports.size() + failures.size()) {

            throw new IllegalArgumentException(
                    "Report processing count mismatch"
            );
        }

        if (reportsWithData + noDataReports != reports.size()) {

            throw new IllegalArgumentException(
                    "Successful report count mismatch"
            );
        }

        if (failedReports != failures.size()) {

            throw new IllegalArgumentException(
                    "Failed report count mismatch"
            );
        }

        long actualDataReports = reports.stream()
                .filter(Vss110Report::hasData)
                .count();

        if (actualDataReports != reportsWithData) {

            throw new IllegalArgumentException(
                    "Financial report count mismatch"
            );
        }
    }

    public String getStatus() {

        if (failedReports == 0) {

            return "SUCCESS";
        }

        if (reports.isEmpty()) {

            return "FAILED";
        }

        return "PARTIALLY_PARSED";
    }

    public boolean isParsingSuccessful() {

        return totalReports > 0 && failedReports == 0;
    }
}