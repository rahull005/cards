package com.example.POC.dto;

public record SettlementProcessingResponse(

        String sre,

        String productName,

        String branchCode,

        boolean summarySre,

        SettlementSummary settlement,

        RestrictionResult restriction,

        boolean eligibleForJournalPreparation

) {
}