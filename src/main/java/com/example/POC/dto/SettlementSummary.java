package com.example.POC.dto;

import com.example.POC.enums.ParticipantRole;

import java.math.BigDecimal;

public record SettlementSummary(

        String sre,

        String currency,

        ParticipantRole participantRole,

        FinancialAmount interchange,

        FinancialAmount reimbursementFees,

        FinancialAmount visaCharges,

        BigDecimal totalCredit,

        BigDecimal totalDebit,

        BigDecimal calculatedNetAmount,

        BigDecimal reportedNetAmount,

        BigDecimal difference,

        boolean reconciled

) {
}