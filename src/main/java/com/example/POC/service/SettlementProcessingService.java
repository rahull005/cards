package com.example.POC.service;

import com.example.POC.dto.*;
import com.example.POC.entity.SreMapping;
import com.example.POC.enums.*;
import com.example.POC.repository.SettlementExceptionRepository;
import com.example.POC.repository.SreMappingRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SettlementProcessingService {

    private final Vss110ParserService parserService;

    private final SettlementCalculationService
            calculationService;

    private final SreMappingRepository
            sreMappingRepository;

    private final SreRestrictionService
            restrictionService;

    private final SettlementExceptionRepository
            exceptionRepository;

    @Transactional
    public List<SettlementProcessingResponse> process(
            MultipartFile file
    ) {

        List<Vss110Report> reports =
                parserService.parseReports(file);

        List<SettlementProcessingResponse> responses =
                new ArrayList<>();

        for (Vss110Report report : reports) {

            Optional<SreMapping> mappingOptional =
                    sreMappingRepository
                            .findBySreAndActiveTrue(
                                    report.sre()
                            );

            boolean reportReconciled =
                    calculationService
                            .validateReportNetSettlement(
                                    report
                            );

            for (ParticipantRole role
                    : ParticipantRole.values()) {

                SettlementSummary summary =
                        calculationService.calculate(
                                report,
                                role
                        );

                boolean hasActivity =

                        summary.interchange().hasActivity()

                                || summary.reimbursementFees()
                                .hasActivity()

                                || summary.visaCharges()
                                .hasActivity();

                if (!hasActivity) {

                    continue;
                }

                SreMapping mapping =
                        mappingOptional.orElse(null);

                RestrictionResult restriction;

                if (!reportReconciled) {

                    restriction =
                            RestrictionResult.reviewRequired(

                                    EscalationTeam
                                            .SETTLEMENT_OPERATIONS,

                                    "Report financial reconciliation failed"
                            );

                } else if (mapping == null) {

                    restriction =
                            RestrictionResult.reviewRequired(

                                    EscalationTeam
                                            .SETTLEMENT_OPERATIONS,

                                    "Unknown or inactive SRE mapping"
                            );

                } else if (!mapping.isSummarySre()
                        && mapping.getParticipantRole() != role) {

                    restriction =
                            RestrictionResult.reviewRequired(

                                    EscalationTeam
                                            .SETTLEMENT_OPERATIONS,

                                    "Participant role does not match SRE mapping"
                            );

                } else {

                    restriction =
                            restrictionService.evaluate(
                                    report,
                                    summary
                            );
                }

                if (restriction.status()
                        != RestrictionStatus.ALLOWED) {

                    saveException(
                            report,
                            summary,
                            restriction
                    );
                }

                boolean eligibleForJournalPreparation =

                        reportReconciled

                                && mapping != null

                                && restriction.status()
                                == RestrictionStatus.ALLOWED;

                responses.add(
                        new SettlementProcessingResponse(

                                report.sre(),

                                mapping == null
                                        ? null
                                        : mapping.getProductName(),

                                mapping == null
                                        ? null
                                        : mapping.getBranchCode(),

                                mapping != null
                                        && mapping.isSummarySre(),

                                summary,

                                restriction,

                                eligibleForJournalPreparation
                        )
                );
            }
        }

        log.info(
                "VSS-110 processing completed. Reports={}, Results={}",
                reports.size(),
                responses.size()
        );

        return List.copyOf(responses);
    }

    private void saveException(

            Vss110Report report,

            SettlementSummary summary,

            RestrictionResult restriction
    ) {

        String eventKey = generateEventKey(

                report,

                summary,

                restriction
        );

        exceptionRepository.insertIfAbsent(

                eventKey,

                report.sre(),

                report.reportId(),

                report.processingDate(),

                report.settlementCurrency(),

                report.settlementScope().name(),

                summary.participantRole().name(),

                restriction.status().name(),

                restriction.escalationTeam().name(),

                restriction.reason()
        );

        log.warn(
                "Settlement exception recorded. Status={}, Team={}",
                restriction.status(),
                restriction.escalationTeam()
        );
    }

    private String generateEventKey(

            Vss110Report report,

            SettlementSummary summary,

            RestrictionResult restriction
    ) {

        String value = String.join(
                "|",

                report.reportId(),

                report.sre(),

                report.processingDate().toString(),

                report.reportDate().toString(),

                report.settlementCurrency(),

                report.settlementScope().name(),

                report.rollupTo(),

                report.fundsTransferEntity(),

                summary.participantRole().name(),

                summary.interchange().toString(),

                summary.reimbursementFees().toString(),

                summary.visaCharges().toString(),

                summary.reportedNetAmount().toPlainString(),

                restriction.status().name(),

                restriction.escalationTeam().name(),

                restriction.reason()
        );

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    value.getBytes(
                            StandardCharsets.UTF_8
                    )
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 algorithm unavailable",
                    exception
            );
        }
    }
}