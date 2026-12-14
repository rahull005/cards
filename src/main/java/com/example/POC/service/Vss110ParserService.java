package com.example.POC.service;

import com.example.POC.dto.Ep747ReportBlock;
import com.example.POC.dto.FinancialAmount;
import com.example.POC.dto.Vss110Report;

import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.ReportSection;
import com.example.POC.enums.SettlementScope;

import com.example.POC.exception.ReportParsingException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class Vss110ParserService {

    private final Ep747FileReader ep747FileReader;

    private static final String REPORT_ID = "VSS-110";

    private static final Pattern NO_DATA_PATTERN =
            Pattern.compile(
                    "\\*+\\s*NO\\s+DATA\\s+FOR\\s+THIS\\s+REPORT\\s*\\*+",
                    Pattern.CASE_INSENSITIVE
            );

    private static final DateTimeFormatter DATE_FORMATTER =
            new DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern("ddMMMyy")
                    .toFormatter(Locale.ENGLISH);

    private static final String MONEY_PATTERN =
            "((?:\\d{1,3}(?:,\\d{3})+|\\d+)\\.\\d{2})";

    private static final Pattern FINANCIAL_ROW_PATTERN =
            Pattern.compile(
                    "^(?:(\\d[\\d,]*)\\s+)?"
                            + MONEY_PATTERN + "\\s+"
                            + MONEY_PATTERN + "\\s+"
                            + MONEY_PATTERN
                            + "\\s*(CR|DB)?$"
            );

    private static final Pattern ROLE_PATTERN =
            Pattern.compile(
                    "^TOTAL\\s+(ISSUER|ACQUIRER|OTHER)\\s+(.+)$"
            );


    public List<Vss110Report> parseReports(
            MultipartFile file
    ) {

        List<Ep747ReportBlock> reportBlocks =
                ep747FileReader.read(file);

        List<Vss110Report> reports =
                new ArrayList<>();

        int reportsWithData = 0;

        int reportsWithoutData = 0;

        for (Ep747ReportBlock block : reportBlocks) {

            if (!REPORT_ID.equals(block.reportId())) {
                continue;
            }

            if (!block.complete()) {

                throw new ReportParsingException(
                        "Incomplete VSS-110 report"
                );
            }

            Vss110Report report =
                    parseSingleReport(block);

            reports.add(report);

            if (report.hasData()) {

                reportsWithData++;

            } else {

                reportsWithoutData++;
            }
        }

        if (reports.isEmpty()) {

            throw new ReportParsingException(
                    "No VSS-110 reports found in EP747 file"
            );
        }

        log.info(
                "VSS-110 parsing completed. "
                        + "Total={}, WithData={}, WithoutData={}",
                reports.size(),
                reportsWithData,
                reportsWithoutData
        );

        return List.copyOf(reports);
    }


    private Vss110Report parseSingleReport(
            Ep747ReportBlock block
    ) {

        String content = block.content();

        String sre = extractRequiredHeader(
                content,
                "REPORTING FOR"
        );

        String rollupTo = extractRequiredHeader(
                content,
                "ROLLUP TO"
        );

        String fundsTransferEntity =
                extractRequiredHeader(
                        content,
                        "FUNDS XFER ENTITY"
                );

        String settlementCurrency =
                extractRequiredHeader(
                        content,
                        "SETTLEMENT CURRENCY"
                );

        SettlementScope settlementScope =
                extractSettlementScope(content);

        LocalDate processingDate =
                extractDate(content, "PROC DATE");

        LocalDate reportDate =
                extractDate(content, "REPORT DATE");

        BigDecimal fundsTransferAmount =
                extractFundsTransferAmount(content);


        /*
         * IMPORTANT:
         * Handle no-data reports before attempting
         * to extract financial sections.
         */

        if (NO_DATA_PATTERN.matcher(content).find()) {

            boolean containsFinancialSections =
                    block.lines()
                            .stream()
                            .map(this::normalizeLine)
                            .anyMatch(line ->
                                    identifySection(line) != null
                                            || line.startsWith(
                                            "NET SETTLEMENT AMOUNT "
                                    )
                            );

            if (containsFinancialSections) {

                throw new ReportParsingException(
                        "Conflicting no-data marker "
                                + "and financial sections"
                );
            }

            return new Vss110Report(

                    REPORT_ID,

                    sre,

                    rollupTo,

                    fundsTransferEntity,

                    settlementCurrency,

                    settlementScope,

                    processingDate,

                    reportDate,

                    fundsTransferAmount,

                    false,

                    Map.of(),

                    Map.of(),

                    null
            );
        }


        Map<ReportSection,
                Map<ParticipantRole, FinancialAmount>> sections =
                new EnumMap<>(ReportSection.class);

        Map<ReportSection, FinancialAmount> sectionTotals =
                new EnumMap<>(ReportSection.class);

        ReportSection currentSection = null;

        FinancialAmount netSettlementAmount = null;


        for (String rawLine : block.lines()) {

            String line = normalizeLine(rawLine);

            if (line.isEmpty()) {
                continue;
            }


            /*
             * Identify section headings.
             */

            ReportSection detectedSection =
                    identifySection(line);

            if (detectedSection != null) {

                currentSection = detectedSection;

                if (sections.containsKey(currentSection)) {

                    throw new ReportParsingException(
                            "Duplicate section: "
                                    + currentSection
                    );
                }

                sections.put(
                        currentSection,
                        new EnumMap<>(ParticipantRole.class)
                );

                continue;
            }


            /*
             * Extract report-level net settlement.
             */

            if (line.startsWith(
                    "NET SETTLEMENT AMOUNT "
            )) {

                if (netSettlementAmount != null) {

                    throw new ReportParsingException(
                            "Duplicate net settlement amount"
                    );
                }

                String amountText =
                        line.substring(
                                "NET SETTLEMENT AMOUNT".length()
                        ).trim();

                netSettlementAmount =
                        parseFinancialAmount(amountText);

                continue;
            }


            if (currentSection == null) {
                continue;
            }


            /*
             * Extract TOTAL ISSUER,
             * TOTAL ACQUIRER and TOTAL OTHER.
             */

            Matcher roleMatcher =
                    ROLE_PATTERN.matcher(line);

            if (roleMatcher.matches()) {

                ParticipantRole role =
                        ParticipantRole.valueOf(
                                roleMatcher.group(1)
                        );

                FinancialAmount amount =
                        parseFinancialAmount(
                                roleMatcher.group(2)
                        );

                Map<ParticipantRole, FinancialAmount>
                        roleAmounts =
                        sections.get(currentSection);

                if (roleAmounts.containsKey(role)) {

                    throw new ReportParsingException(
                            "Duplicate participant role: "
                                    + role
                                    + " in section "
                                    + currentSection
                    );
                }

                roleAmounts.put(role, amount);

                continue;
            }


            /*
             * Extract section-level totals.
             */

            String totalLabel =
                    getSectionTotalLabel(currentSection);

            if (totalLabel != null
                    && line.startsWith(totalLabel + " ")) {

                String amountText =
                        line.substring(
                                totalLabel.length()
                        ).trim();

                FinancialAmount amount =
                        parseFinancialAmount(amountText);

                if (sectionTotals.containsKey(
                        currentSection
                )) {

                    throw new ReportParsingException(
                            "Duplicate section total: "
                                    + currentSection
                    );
                }

                sectionTotals.put(
                        currentSection,
                        amount
                );
            }
        }


        /*
         * Validate only reports containing data.
         */

        validateRequiredSections(
                sections,
                sectionTotals,
                netSettlementAmount
        );


        return new Vss110Report(

                REPORT_ID,

                sre,

                rollupTo,

                fundsTransferEntity,

                settlementCurrency,

                settlementScope,

                processingDate,

                reportDate,

                fundsTransferAmount,

                true,

                sections,

                sectionTotals,

                netSettlementAmount
        );
    }


    private ReportSection identifySection(
            String line
    ) {

        return switch (line) {

            case "INTERCHANGE VALUE" ->
                    ReportSection.INTERCHANGE_VALUE;

            case "REIMBURSEMENT FEES" ->
                    ReportSection.REIMBURSEMENT_FEES;

            case "VISA CHARGES" ->
                    ReportSection.VISA_CHARGES;

            case "TOTAL" ->
                    ReportSection.TOTAL;

            default -> null;
        };
    }


    private String getSectionTotalLabel(
            ReportSection section
    ) {

        return switch (section) {

            case INTERCHANGE_VALUE ->
                    "TOTAL INTERCHANGE VALUE";

            case REIMBURSEMENT_FEES ->
                    "TOTAL REIMBURSEMENT FEES";

            case VISA_CHARGES ->
                    "TOTAL VISA CHARGES";

            default -> null;
        };
    }


    private FinancialAmount parseFinancialAmount(
            String text
    ) {

        Matcher matcher =
                FINANCIAL_ROW_PATTERN.matcher(
                        text.trim()
                );

        if (!matcher.matches()) {

            throw new ReportParsingException(
                    "Invalid VSS-110 financial row format"
            );
        }

        Long count = null;

        if (matcher.group(1) != null) {

            count = Long.parseLong(
                    matcher.group(1)
                            .replace(",", "")
            );
        }

        BigDecimal creditAmount =
                toBigDecimal(matcher.group(2));

        BigDecimal debitAmount =
                toBigDecimal(matcher.group(3));

        BigDecimal netAmount =
                toBigDecimal(matcher.group(4));

        String direction = matcher.group(5);

        BigDecimal signedNetAmount =
                applyDirection(
                        netAmount,
                        direction
                );

        return new FinancialAmount(

                count,

                creditAmount,

                debitAmount,

                signedNetAmount
        );
    }


    private BigDecimal applyDirection(
            BigDecimal amount,
            String direction
    ) {

        if ("DB".equals(direction)) {

            return amount.negate();
        }

        if ("CR".equals(direction)) {

            return amount;
        }

        if (amount.signum() == 0) {

            return BigDecimal.ZERO;
        }

        throw new ReportParsingException(
                "Missing CR/DB direction "
                        + "for non-zero amount"
        );
    }


    private BigDecimal toBigDecimal(
            String value
    ) {

        return new BigDecimal(
                value.replace(",", "").trim()
        );
    }


    private String extractRequiredHeader(
            String content,
            String header
    ) {

        Pattern pattern = Pattern.compile(

                Pattern.quote(header)
                        + ":[ \\t]*([^\\s]+)",

                Pattern.CASE_INSENSITIVE
        );

        Matcher matcher =
                pattern.matcher(content);

        if (!matcher.find()) {

            throw new ReportParsingException(
                    "Missing required header: " + header
            );
        }

        return matcher.group(1).trim();
    }


    private LocalDate extractDate(
            String content,
            String header
    ) {

        String date =
                extractRequiredHeader(
                        content,
                        header
                );

        try {

            return LocalDate.parse(
                    date,
                    DATE_FORMATTER
            );

        } catch (Exception exception) {

            throw new ReportParsingException(
                    "Invalid date in header: " + header,
                    exception
            );
        }
    }


    private SettlementScope extractSettlementScope(
            String content
    ) {

        if (content.contains(
                "INTERNATIONAL SETTLEMENT SERVICE"
        )) {

            return SettlementScope.INTERNATIONAL;
        }

        if (content.contains("EGYPT NATIONAL NET SERVICE")
                || content.contains("NATIONAL SETTLEMENT SERVICE")) {

            return SettlementScope.NATIONAL;
        }

        throw new ReportParsingException(
                "Unable to identify settlement scope"
        );
    }


    private BigDecimal extractFundsTransferAmount(
            String content
    ) {

        Pattern pattern = Pattern.compile(

                "(?m)^\\s*FUNDS TRANSFER AMOUNT:"
                        + "[ \\t]*([^\\r\\n]+)"
        );

        Matcher matcher =
                pattern.matcher(content);

        if (!matcher.find()) {

            return null;
        }

        String amountText =
                matcher.group(1).trim();

        Pattern amountPattern = Pattern.compile(

                "^" + MONEY_PATTERN
                        + "\\s*(CR|DB)?$"
        );

        Matcher amountMatcher =
                amountPattern.matcher(amountText);

        if (!amountMatcher.matches()) {

            throw new ReportParsingException(
                    "Invalid funds transfer amount"
            );
        }

        BigDecimal amount =
                toBigDecimal(
                        amountMatcher.group(1)
                );

        return applyDirection(
                amount,
                amountMatcher.group(2)
        );
    }


    private String normalizeLine(
            String line
    ) {

        return line
                .replace("\uFEFF", "")
                .replace("\f", "")
                .replace('\u00A0', ' ')
                .trim()
                .replaceAll("\\s+", " ");
    }


    private void validateRequiredSections(

            Map<ReportSection,
                    Map<ParticipantRole, FinancialAmount>>
                    sections,

            Map<ReportSection, FinancialAmount>
                    sectionTotals,

            FinancialAmount netSettlementAmount

    ) {

        List<ReportSection> requiredSections =
                List.of(

                        ReportSection.INTERCHANGE_VALUE,

                        ReportSection.REIMBURSEMENT_FEES,

                        ReportSection.VISA_CHARGES,

                        ReportSection.TOTAL
                );

        for (ReportSection section : requiredSections) {

            Map<ParticipantRole, FinancialAmount> amounts =
                    sections.get(section);

            if (amounts == null) {

                throw new ReportParsingException(
                        "Missing section: " + section
                );
            }

            for (ParticipantRole role :
                    ParticipantRole.values()) {

                if (!amounts.containsKey(role)) {

                    throw new ReportParsingException(
                            "Missing role: "
                                    + role
                                    + " in section: "
                                    + section
                    );
                }
            }

            if (section != ReportSection.TOTAL
                    && !sectionTotals.containsKey(section)) {

                throw new ReportParsingException(
                        "Missing section total: "
                                + section
                );
            }
        }

        if (netSettlementAmount == null) {

            throw new ReportParsingException(
                    "Missing net settlement amount"
            );
        }
    }
}