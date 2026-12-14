package com.example.POC.service;

import com.example.POC.dto.RestrictionResult;
import com.example.POC.dto.SettlementSummary;
import com.example.POC.dto.Vss110Report;
import com.example.POC.entity.SreRestrictionRule;
import com.example.POC.enums.EscalationTeam;
import com.example.POC.repository.SreRestrictionRuleRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SreRestrictionService {

    private final SreRestrictionRuleRepository
            restrictionRuleRepository;

    public RestrictionResult evaluate(

            Vss110Report report,

            SettlementSummary summary
    ) {

        List<SreRestrictionRule> applicableRules =
                restrictionRuleRepository
                        .findBySreAndCurrencyAndSettlementScopeAndParticipantRoleAndActiveTrue(

                                report.sre(),

                                report.settlementCurrency(),

                                report.settlementScope(),

                                summary.participantRole()
                        )
                        .stream()
                        .filter(rule ->
                                isEffective(
                                        rule,
                                        report.processingDate()
                                )
                        )
                        .toList();

        if (applicableRules.isEmpty()) {

            return RestrictionResult.allowed();
        }

        if (applicableRules.size() > 1) {

            return RestrictionResult.reviewRequired(

                    EscalationTeam.SETTLEMENT_OPERATIONS,

                    "Multiple applicable restriction rules"
            );
        }

        SreRestrictionRule rule =
                applicableRules.get(0);

        if (rule.isBlockTransactionActivity()
                && summary.interchange().hasActivity()) {

            return RestrictionResult.blocked(

                    rule.getEscalationTeam(),

                    "Restricted SRE contains transaction activity"
            );
        }

        if (rule.isReviewFeeCredit()

                && summary.reimbursementFees()
                .creditAmount().signum() > 0) {

            return RestrictionResult.reviewRequired(

                    rule.getEscalationTeam(),

                    "Restricted SRE contains reimbursement fee credit"
            );
        }

        if (rule.isReviewFeeDebit()

                && summary.reimbursementFees()
                .debitAmount().signum() > 0) {

            return RestrictionResult.reviewRequired(

                    rule.getEscalationTeam(),

                    "Restricted SRE contains reimbursement fee debit"
            );
        }

        return RestrictionResult.allowed();
    }

    private boolean isEffective(

            SreRestrictionRule rule,

            LocalDate processingDate
    ) {

        boolean afterStart =
                !processingDate.isBefore(
                        rule.getEffectiveFrom()
                );

        boolean beforeEnd =
                rule.getEffectiveTo() == null

                        || !processingDate.isAfter(
                        rule.getEffectiveTo()
                );

        return afterStart && beforeEnd;
    }
}