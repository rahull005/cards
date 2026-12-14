package com.example.POC.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public record FinancialAmount(

        Long count,

        BigDecimal creditAmount,

        BigDecimal debitAmount,

        BigDecimal reportedNetAmount

) {

    public FinancialAmount {

        if (count != null && count < 0) {

            throw new IllegalArgumentException(
                    "Transaction count cannot be negative"
            );
        }

        creditAmount = normalizeAmount(
                creditAmount,
                "Credit amount"
        );

        debitAmount = normalizeAmount(
                debitAmount,
                "Debit amount"
        );

        reportedNetAmount = normalizeAmount(
                reportedNetAmount,
                "Reported net amount"
        );

        if (creditAmount.signum() < 0) {

            throw new IllegalArgumentException(
                    "Credit amount cannot be negative"
            );
        }

        if (debitAmount.signum() < 0) {

            throw new IllegalArgumentException(
                    "Debit amount cannot be negative"
            );
        }
    }

    public BigDecimal calculateNetAmount() {

        return creditAmount.subtract(debitAmount);
    }

    public BigDecimal difference() {

        return calculateNetAmount()
                .subtract(reportedNetAmount);
    }

    public boolean isBalanced() {

        return difference().signum() == 0;
    }

    public boolean hasActivity() {

        return (count != null && count > 0)
                || creditAmount.signum() != 0
                || debitAmount.signum() != 0
                || reportedNetAmount.signum() != 0;
    }

    private static BigDecimal normalizeAmount(
            BigDecimal amount,
            String fieldName
    ) {

        Objects.requireNonNull(
                amount,
                fieldName + " is required"
        );

        return amount.setScale(
                2,
                RoundingMode.UNNECESSARY
        );
    }
}