package com.example.POC.dto;

import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.ReportSection;
import com.example.POC.enums.SettlementScope;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record Vss110Report(

        String reportId,

        String sre,

        String rollupTo,

        String fundsTransferEntity,

        String settlementCurrency,

        SettlementScope settlementScope,

        LocalDate processingDate,

        LocalDate reportDate,

        BigDecimal fundsTransferAmount,

        boolean hasData,

        Map<ReportSection,
                Map<ParticipantRole, FinancialAmount>> sections,

        Map<ReportSection, FinancialAmount> sectionTotals,

        FinancialAmount netSettlementAmount

) {

    private static final Set<ReportSection> REQUIRED_SECTIONS =
            Set.of(
                    ReportSection.INTERCHANGE_VALUE,
                    ReportSection.REIMBURSEMENT_FEES,
                    ReportSection.VISA_CHARGES,
                    ReportSection.TOTAL
            );

    private static final Set<ReportSection> REQUIRED_TOTALS =
            Set.of(
                    ReportSection.INTERCHANGE_VALUE,
                    ReportSection.REIMBURSEMENT_FEES,
                    ReportSection.VISA_CHARGES
            );

    private static final Set<ParticipantRole> REQUIRED_ROLES =
            Set.of(
                    ParticipantRole.ISSUER,
                    ParticipantRole.ACQUIRER,
                    ParticipantRole.OTHER
            );

    /*
     * Compact constructor.
     *
     * Executed whenever a Vss110Report object is created.
     */
    public Vss110Report {

        reportId = requireText(reportId, "reportId");

        sre = requireText(sre, "sre");

        rollupTo = requireText(rollupTo, "rollupTo");

        fundsTransferEntity = requireText(
                fundsTransferEntity,
                "fundsTransferEntity"
        );

        settlementCurrency = requireText(
                settlementCurrency,
                "settlementCurrency"
        );

        if (!"VSS-110".equals(reportId)) {

            throw new IllegalArgumentException(
                    "Invalid report ID for VSS-110"
            );
        }

        if (!settlementCurrency.matches("[A-Z]{3}")) {

            throw new IllegalArgumentException(
                    "Invalid settlement currency format"
            );
        }

        Objects.requireNonNull(
                settlementScope,
                "Settlement scope is required"
        );

        Objects.requireNonNull(
                processingDate,
                "Processing date is required"
        );

        Objects.requireNonNull(
                reportDate,
                "Report date is required"
        );

        Objects.requireNonNull(
                sections,
                "Sections cannot be null"
        );

        Objects.requireNonNull(
                sectionTotals,
                "Section totals cannot be null"
        );

        /*
         * Create immutable copies.
         */
        sections = immutableSections(sections);

        sectionTotals = Map.copyOf(sectionTotals);

        /*
         * Validate report consistency.
         */
        if (hasData) {

            validateFinancialReport(
                    sections,
                    sectionTotals,
                    netSettlementAmount
            );

        } else {

            validateNoDataReport(
                    sections,
                    sectionTotals,
                    netSettlementAmount,
                    fundsTransferAmount
            );
        }
    }

    public boolean isNoData() {

        return !hasData;
    }

    public boolean isSummaryReport() {

        return sre.equals(rollupTo);
    }

    public boolean isChildReport() {

        return !isSummaryReport();
    }

    public FinancialAmount getAmount(
            ReportSection section,
            ParticipantRole role
    ) {

        ensureFinancialData();

        Objects.requireNonNull(section, "Section is required");

        Objects.requireNonNull(role, "Role is required");

        Map<ParticipantRole, FinancialAmount> amounts =
                sections.get(section);

        if (amounts == null) {

            throw new IllegalArgumentException(
                    "Missing section: " + section
            );
        }

        FinancialAmount amount = amounts.get(role);

        if (amount == null) {

            throw new IllegalArgumentException(
                    "Missing participant role: "
                            + role
                            + " in section: "
                            + section
            );
        }

        return amount;
    }

    public FinancialAmount getSectionTotal(
            ReportSection section
    ) {

        ensureFinancialData();

        Objects.requireNonNull(
                section,
                "Section is required"
        );

        FinancialAmount amount =
                sectionTotals.get(section);

        if (amount == null) {

            throw new IllegalArgumentException(
                    "Missing section total: " + section
            );
        }

        return amount;
    }

    public FinancialAmount getNetSettlementAmount() {

        ensureFinancialData();

        return netSettlementAmount;
    }

    private void ensureFinancialData() {

        if (!hasData) {

            throw new IllegalStateException(
                    "Report contains no financial data"
            );
        }
    }

    private static String requireText(
            String value,
            String fieldName
    ) {

        if (value == null || value.isBlank()) {

            throw new IllegalArgumentException(
                    fieldName + " is required"
            );
        }

        return value.strip();
    }

    private static Map<ReportSection,
            Map<ParticipantRole, FinancialAmount>>
    immutableSections(

            Map<ReportSection,
                    Map<ParticipantRole, FinancialAmount>> source

    ) {

        Map<ReportSection,
                Map<ParticipantRole, FinancialAmount>> copy =
                new EnumMap<>(ReportSection.class);

        source.forEach((section, amounts) -> {

            Objects.requireNonNull(
                    section,
                    "Section cannot be null"
            );

            Objects.requireNonNull(
                    amounts,
                    "Section amounts cannot be null"
            );

            copy.put(
                    section,
                    Map.copyOf(amounts)
            );
        });

        return Map.copyOf(copy);
    }

    private static void validateFinancialReport(

            Map<ReportSection,
                    Map<ParticipantRole, FinancialAmount>> sections,

            Map<ReportSection, FinancialAmount> sectionTotals,

            FinancialAmount netSettlementAmount

    ) {

        if (!sections.keySet().equals(REQUIRED_SECTIONS)) {

            throw new IllegalArgumentException(
                    "Missing or unexpected financial sections"
            );
        }

        for (ReportSection section : REQUIRED_SECTIONS) {

            Map<ParticipantRole, FinancialAmount> amounts =
                    sections.get(section);

            if (!amounts.keySet().equals(REQUIRED_ROLES)) {

                throw new IllegalArgumentException(
                        "Missing or unexpected participant roles "
                                + "in section: "
                                + section
                );
            }
        }

        if (!sectionTotals.keySet().equals(REQUIRED_TOTALS)) {

            throw new IllegalArgumentException(
                    "Missing or unexpected section totals"
            );
        }

        Objects.requireNonNull(
                netSettlementAmount,
                "Net settlement amount is required"
        );
    }

    private static void validateNoDataReport(

            Map<ReportSection,
                    Map<ParticipantRole, FinancialAmount>> sections,

            Map<ReportSection, FinancialAmount> sectionTotals,

            FinancialAmount netSettlementAmount,

            BigDecimal fundsTransferAmount

    ) {

        if (!sections.isEmpty()
                || !sectionTotals.isEmpty()
                || netSettlementAmount != null) {

            throw new IllegalArgumentException(
                    "NO DATA report cannot contain financial rows"
            );
        }

        if (fundsTransferAmount != null
                && fundsTransferAmount.signum() != 0) {

            throw new IllegalArgumentException(
                    "NO DATA report contains a non-zero "
                            + "funds transfer amount"
            );
        }
    }
}