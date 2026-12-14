package com.example.POC.service;

import com.example.POC.dto.FinancialAmount;
import com.example.POC.dto.SettlementSummary;
import com.example.POC.dto.Vss110Report;
import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.ReportSection;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class SettlementCalculationService {

    public SettlementSummary calculate(

            Vss110Report report,

            ParticipantRole role
    ) {

        FinancialAmount interchange =
                report.getAmount(
                        ReportSection.INTERCHANGE_VALUE,
                        role
                );

        FinancialAmount reimbursement =
                report.getAmount(
                        ReportSection.REIMBURSEMENT_FEES,
                        role
                );

        FinancialAmount visaCharges =
                report.getAmount(
                        ReportSection.VISA_CHARGES,
                        role
                );

        FinancialAmount reportedTotal =
                report.getAmount(
                        ReportSection.TOTAL,
                        role
                );

        BigDecimal totalCredit =
                interchange.creditAmount()
                        .add(reimbursement.creditAmount())
                        .add(visaCharges.creditAmount());

        BigDecimal totalDebit =
                interchange.debitAmount()
                        .add(reimbursement.debitAmount())
                        .add(visaCharges.debitAmount());

        BigDecimal calculatedNet =
                totalCredit.subtract(totalDebit);

        BigDecimal reportedNet =
                reportedTotal.reportedNetAmount();

        BigDecimal difference =
                calculatedNet.subtract(reportedNet);

        boolean reconciled =

                interchange.isBalanced()

                        && reimbursement.isBalanced()

                        && visaCharges.isBalanced()

                        && reportedTotal.isBalanced()

                        && totalCredit.compareTo(
                        reportedTotal.creditAmount()
                ) == 0

                        && totalDebit.compareTo(
                        reportedTotal.debitAmount()
                ) == 0

                        && difference.signum() == 0;

        return new SettlementSummary(

                report.sre(),

                report.settlementCurrency(),

                role,

                interchange,

                reimbursement,

                visaCharges,

                totalCredit,

                totalDebit,

                calculatedNet,

                reportedNet,

                difference,

                reconciled
        );
    }

    public boolean validateReportNetSettlement(
            Vss110Report report
    ) {

        BigDecimal totalCredit = BigDecimal.ZERO;

        BigDecimal totalDebit = BigDecimal.ZERO;

        for (ParticipantRole role
                : ParticipantRole.values()) {

            SettlementSummary summary =
                    calculate(report, role);

            if (!summary.reconciled()) {

                return false;
            }

            totalCredit = totalCredit.add(
                    summary.totalCredit()
            );

            totalDebit = totalDebit.add(
                    summary.totalDebit()
            );
        }

        FinancialAmount net =
                report.netSettlementAmount();

        return net.isBalanced()

                && totalCredit.compareTo(
                net.creditAmount()
        ) == 0

                && totalDebit.compareTo(
                net.debitAmount()
        ) == 0

                && totalCredit.subtract(totalDebit)
                .compareTo(
                        net.reportedNetAmount()
                ) == 0;
    }
}