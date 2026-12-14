package com.example.POC.service;

import com.example.POC.dto.FinancialAmount;
import com.example.POC.dto.Vss110Report;

import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.ReportSection;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class Vss110ValidationService {

    private static final List<ReportSection> FINANCIAL_SECTIONS =
            List.of(
                    ReportSection.INTERCHANGE_VALUE,
                    ReportSection.REIMBURSEMENT_FEES,
                    ReportSection.VISA_CHARGES
            );

    private static final List<ParticipantRole> ROLES =
            List.of(
                    ParticipantRole.ISSUER,
                    ParticipantRole.ACQUIRER,
                    ParticipantRole.OTHER
            );

    public List<String> validate(Vss110Report report) {

        List<String> errors = new ArrayList<>();

        if (!report.hasData()) {

            return List.of();
        }

        validateIndividualRows(report, errors);

        validateSectionTotals(report, errors);

        validateParticipantTotals(report, errors);

        validateNetSettlement(report, errors);

        return List.copyOf(errors);
    }

    private void validateIndividualRows(
            Vss110Report report,
            List<String> errors
    ) {

        report.sections().forEach((section, amounts) -> {

            amounts.forEach((role, amount) -> {

                validateRow(
                        amount,
                        section + " / " + role,
                        errors
                );
            });
        });

        report.sectionTotals().forEach((section, amount) -> {

            validateRow(
                    amount,
                    "Section total / " + section,
                    errors
            );
        });

        validateRow(
                report.getNetSettlementAmount(),
                "NET SETTLEMENT AMOUNT",
                errors
        );
    }

    private void validateRow(
            FinancialAmount amount,
            String context,
            List<String> errors
    ) {

        if (!amount.isBalanced()) {

            errors.add(
                    context + ": Credit minus debit "
                            + "does not match reported net"
            );
        }
    }

    private void validateSectionTotals(
            Vss110Report report,
            List<String> errors
    ) {

        for (ReportSection section : FINANCIAL_SECTIONS) {

            List<FinancialAmount> amounts = ROLES.stream()
                    .map(role -> report.getAmount(section, role))
                    .toList();

            FinancialAmount expected =
                    sumAmounts(amounts);

            FinancialAmount actual =
                    report.getSectionTotal(section);

            compareAmounts(
                    expected,
                    actual,
                    "Section total / " + section,
                    errors
            );

            if (section == ReportSection.INTERCHANGE_VALUE) {

                validateInterchangeCount(
                        amounts,
                        actual,
                        errors
                );
            }
        }
    }

    private void validateParticipantTotals(
            Vss110Report report,
            List<String> errors
    ) {

        for (ParticipantRole role : ROLES) {

            List<FinancialAmount> amounts =
                    FINANCIAL_SECTIONS.stream()
                            .map(section ->
                                    report.getAmount(
                                            section,
                                            role
                                    )
                            )
                            .toList();

            FinancialAmount expected =
                    sumAmounts(amounts);

            FinancialAmount actual =
                    report.getAmount(
                            ReportSection.TOTAL,
                            role
                    );

            compareAmounts(
                    expected,
                    actual,
                    "Participant total / " + role,
                    errors
            );
        }
    }

    private void validateNetSettlement(
            Vss110Report report,
            List<String> errors
    ) {

        List<FinancialAmount> roleTotals =
                ROLES.stream()
                        .map(role ->
                                report.getAmount(
                                        ReportSection.TOTAL,
                                        role
                                )
                        )
                        .toList();

        FinancialAmount expected =
                sumAmounts(roleTotals);

        FinancialAmount actual =
                report.getNetSettlementAmount();

        compareAmounts(
                expected,
                actual,
                "NET SETTLEMENT AMOUNT",
                errors
        );
    }

    private void validateInterchangeCount(

            List<FinancialAmount> amounts,

            FinancialAmount total,

            List<String> errors

    ) {

        if (total.count() == null
                || amounts.stream()
                .anyMatch(amount -> amount.count() == null)) {

            errors.add(
                    "INTERCHANGE_VALUE: Missing transaction count"
            );

            return;
        }

        try {

            long calculatedCount = 0;

            for (FinancialAmount amount : amounts) {

                calculatedCount = Math.addExact(
                        calculatedCount,
                        amount.count()
                );
            }

            if (calculatedCount != total.count()) {

                errors.add(
                        "INTERCHANGE_VALUE: "
                                + "Transaction count mismatch"
                );
            }

        } catch (ArithmeticException exception) {

            errors.add(
                    "INTERCHANGE_VALUE: "
                            + "Transaction count overflow"
            );
        }
    }

    private FinancialAmount sumAmounts(
            List<FinancialAmount> amounts
    ) {

        BigDecimal credit = BigDecimal.ZERO;

        BigDecimal debit = BigDecimal.ZERO;

        BigDecimal net = BigDecimal.ZERO;

        for (FinancialAmount amount : amounts) {

            credit = credit.add(amount.creditAmount());

            debit = debit.add(amount.debitAmount());

            net = net.add(amount.reportedNetAmount());
        }

        return new FinancialAmount(
                null,
                credit,
                debit,
                net
        );
    }

    private void compareAmounts(

            FinancialAmount expected,

            FinancialAmount actual,

            String context,

            List<String> errors

    ) {

        if (expected.creditAmount()
                .compareTo(actual.creditAmount()) != 0) {

            errors.add(
                    context + ": Credit amount mismatch"
            );
        }

        if (expected.debitAmount()
                .compareTo(actual.debitAmount()) != 0) {

            errors.add(
                    context + ": Debit amount mismatch"
            );
        }

        if (expected.reportedNetAmount()
                .compareTo(actual.reportedNetAmount()) != 0) {

            errors.add(
                    context + ": Net amount mismatch"
            );
        }
    }
}