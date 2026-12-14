package com.example.POC.service;

import com.example.POC.dto.ReportBlock;
import com.example.POC.dto.ReportBlockEntry;
import com.example.POC.entity.Report;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class UnifiedReportParserService1 {

        private final ObjectMapper mapper = new ObjectMapper();

        public List<Report> parseReports(MultipartFile file) throws Exception {
            List<String> lines = readAllLines(file);

            // Split file into multiple report sections by "REPORT ID:"
            List<List<String>> reportSections = splitReports(lines);

            List<Report> reports = new ArrayList<>();
            for (List<String> section : reportSections) {
                reports.add(parseSingleReport(section));
            }

            return reports;
        }

        private Report parseSingleReport(List<String> lines) {
            // Extract headers
            Map<String, String> headers = extractHeaders(lines);
            String reportId = headers.getOrDefault("REPORT ID", "").trim();

            // Extract blocks
            List<ReportBlock> blocks = extractBlocks(reportId, lines);

            return Report.builder()
                    .reportId(reportId)
                    .reportingFor(headers.getOrDefault("REPORTING FOR", ""))
                    .rollupTo(headers.getOrDefault("ROLLUP TO", ""))
                    .fundsXferEntity(headers.getOrDefault("FUNDS XFER ENTITY", ""))
                    .settlementCurrency(headers.getOrDefault("SETTLEMENT CURRENCY", ""))
                    .fundsTransferAmount(headers.getOrDefault("FUNDS TRANSFER AMOUNT", ""))
                    .procDate(headers.getOrDefault("PROC DATE", ""))
                    .reportDate(headers.getOrDefault("REPORT DATE", ""))
                    .pageNumber(headers.getOrDefault("PAGE", ""))
                    .reportJson(blocks)
                    .build();
        }

        // --- Split multiple reports ---
        private List<List<String>> splitReports(List<String> lines) {
            List<List<String>> reports = new ArrayList<>();
            List<String> current = new ArrayList<>();

            for (String line : lines) {
                if (line.trim().startsWith("REPORT ID:")) {
                    if (!current.isEmpty()) {
                        reports.add(new ArrayList<>(current));
                        current.clear();
                    }
                }
                current.add(line);
            }

            if (!current.isEmpty()) {
                reports.add(current);
            }

            return reports;
        }

        // --- File Reader ---
        private List<String> readAllLines(MultipartFile file) throws Exception {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.toList());
            }
        }


    // --- Header Extraction ---
    private Map<String, String> extractHeaders(List<String> lines) {
        Map<String, String> headers = new HashMap<>();

        Pattern reportIdPattern = Pattern.compile("REPORT ID:\\s*(\\S+)");
        Pattern reportingForPattern2 = Pattern.compile("REPORTING FOR:\\s*(.+?)\\s{2,}(.+?)\\s{2,}PROC DATE:\\s*(\\S+)");
        Pattern reportingForPattern = Pattern.compile("REPORTING FOR:\\s*(\\S+)(.*\\bPROC DATE:\\s*(\\S+))?");
        Pattern rollupPattern = Pattern.compile("ROLLUP TO:\\s*(.+?)\\s{2,}(.+?)\\s{2,}REPORT DATE:\\s*(\\S+)");
        Pattern fundsXferPattern = Pattern.compile("FUNDS XFER ENTITY:\\s*(.+)");
        Pattern settlementCurrencyPattern = Pattern.compile("SETTLEMENT CURRENCY:\\s*(\\S+)");
        Pattern fundsTransferAmountPattern = Pattern.compile("FUNDS TRANSFER AMOUNT:\\s*([\\d,\\.]+\\S*)");
        Pattern procDatePattern = Pattern.compile("PROC DATE:\\s*(\\S+)");
        Pattern reportDatePattern = Pattern.compile("REPORT DATE:\\s*(\\S+)");
        Pattern pagePattern = Pattern.compile("PAGE:\\s*(\\S+)");

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher m;

            m = reportIdPattern.matcher(line);
            if (m.find()) headers.put("REPORT ID", m.group(1));

            m = reportingForPattern2.matcher(raw);
            if (m.find()) {
                headers.put("REPORTING FOR", m.group(1).trim());
                headers.put("PROC DATE", m.group(3).trim());
            } else {
                m = reportingForPattern.matcher(raw);
                if (m.find() && !headers.containsKey("REPORTING FOR")) {
                    headers.put("REPORTING FOR", m.group(1).trim());
                    if (m.group(3) != null) headers.put("PROC DATE", m.group(3).trim());
                }
            }

            m = rollupPattern.matcher(raw);
            if (m.find()) {
                headers.put("ROLLUP TO", m.group(1).trim());
                headers.put("REPORT DATE", m.group(3).trim());
            }

            m = fundsXferPattern.matcher(line);
            if (m.find()) headers.put("FUNDS XFER ENTITY", m.group(1).trim());

            m = settlementCurrencyPattern.matcher(line);
            if (m.find()) headers.put("SETTLEMENT CURRENCY", m.group(1));

            m = fundsTransferAmountPattern.matcher(line);
            if (m.find()) headers.put("FUNDS TRANSFER AMOUNT", m.group(1));

            m = procDatePattern.matcher(line);
            if (m.find()) headers.put("PROC DATE", m.group(1));

            m = reportDatePattern.matcher(line);
            if (m.find()) headers.put("REPORT DATE", m.group(1));

            m = pagePattern.matcher(line);
            if (m.find()) headers.put("PAGE", m.group(1));
        }

        return headers;
    }




    // --- Block Extraction with dispatcher ---
//    private List<ReportBlock> extractBlocks(String reportId, List<String> lines) {
//        List<ReportBlock> blocks = new ArrayList<>();
//        Set<String> knownBlocks = Set.of(
//                "ACQUIRER TRANSACTIONS",
//                "ISSUER TRANSACTIONS",
//                "OTHER TRANSACTIONS",
//                "INTERCHANGE VALUE",
//                "REIMBURSEMENT FEES",
//                "VISA CHARGES",
//                "TOTAL",
//                "FINAL SETTLEMENT NET AMOUNT",
//                "NET SETTLEMENT AMOUNT"
//        );
//
//        List<String> buffer = new ArrayList<>();
//        String currentBlock = null;
//
//        for (String raw : lines) {
//            String trimmed = raw.trim();
//            if (trimmed.isEmpty()) continue;
//
//            String uppercase = trimmed.replaceAll("\\s+", " ").toUpperCase();
//            if (knownBlocks.contains(uppercase)) {
//                if (currentBlock != null && !buffer.isEmpty()) {
//                    blocks.add(buildBlock(reportId, currentBlock, buffer));
//                    buffer.clear();
//                }
//                currentBlock = uppercase;
//            } else if (currentBlock != null) {
//                buffer.add(raw);
//            }
//        }
//
//        if (currentBlock != null && !buffer.isEmpty()) {
//            blocks.add(buildBlock(reportId, currentBlock, buffer));
//        }
//
//        if (blocks.isEmpty()) {
//            blocks.add(buildBlock(reportId, "RAW", lines));
//        }
//
//        return blocks;
//    }


// THIS METHOD IS FOR DYNAMIC BLOCK NOT STATIC AS IN ABOVE COMMENTED CODE
    private List<ReportBlock> extractBlocks(String reportId, List<String> lines) {
        List<ReportBlock> blocks = new ArrayList<>();
        List<String> buffer = new ArrayList<>();
        String currentBlock = null;

        // Detect block header pattern dynamically (all caps, no digits, reasonable length)
        Pattern blockHeaderPattern = Pattern.compile("^[A-Z ]{3,}$");

        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;

            String normalized = trimmed.replaceAll("\\s+", " ");

            if (blockHeaderPattern.matcher(normalized).matches()) {
                // save previous block
                if (currentBlock != null && !buffer.isEmpty()) {
                    blocks.add(buildBlock(reportId, currentBlock, buffer));
                    buffer.clear();
                }
                currentBlock = normalized;
            } else if (currentBlock != null) {
                buffer.add(raw);
            }
        }

        if (currentBlock != null && !buffer.isEmpty()) {
            blocks.add(buildBlock(reportId, currentBlock, buffer));
        }

        if (blocks.isEmpty()) {
            blocks.add(buildBlock(reportId, "RAW", lines));
        }

        return blocks;
    }



    private ReportBlock buildBlock(String reportId, String blockName, List<String> buffer) {
        List<ReportBlockEntry> entries = parseBlockEntries(reportId, buffer);
        return ReportBlock.builder().blockName(blockName).entries(entries).build();
    }

    // --- Dispatcher for different VSS report formats ---
    private List<ReportBlockEntry> parseBlockEntries(String reportId, List<String> blockLines) {
        if ("VSS-110".equalsIgnoreCase(reportId)) {
            return parseBlockEntriesVSS110(blockLines);
        } else if ("VSS-115".equalsIgnoreCase(reportId)) {
            return parseBlockEntriesVSS115(blockLines);
        }  else if ("VSS-116".equalsIgnoreCase(reportId)) {
            return parseBlockEntriesVSS115(blockLines);
        }else {
            return Collections.emptyList();
        }
    }


    // --- VSS-110 parser ---
    private List<ReportBlockEntry> parseBlockEntriesVSS110(List<String> blockLines) {
        List<ReportBlockEntry> results = new ArrayList<>();
        Pattern linePattern = Pattern.compile(
                "^\\s*([A-Z0-9 \\-\\(\\)\\/&]+?)\\s{2,}([\\d,]+)?\\s{2,}([\\d,\\.]+\\S*)?\\s{2,}([\\d,\\.]+\\S*)?\\s{2,}([\\d,\\.]+\\S*)?\\s*$"
        );

        for (String raw : blockLines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher m = linePattern.matcher(raw);
            if (m.find()) {
                String label = Optional.ofNullable(m.group(1)).map(String::trim).orElse("");
                String count = Optional.ofNullable(m.group(2)).map(String::trim).orElse("");
                String creditAmount = normalizeAmount(m.group(3));
                String debitAmount = normalizeAmount(m.group(4));
                String totalAmount = normalizeAmount(m.group(5));

                results.add(ReportBlockEntry.builder()
                        .label(label)
                        .count(count)
                        .creditAmount(creditAmount)
                        .debitAmount(debitAmount)
                        .totalAmount(totalAmount)
                        .build());
            } else {
                results.add(ReportBlockEntry.builder()
                        .label(line)
                        .count("")
                        .creditAmount("")
                        .debitAmount("")
                        .totalAmount("")
                        .build());
            }
        }
        return results;
    }

    // --- VSS-115 and VSS-116 parser ---
    private List<ReportBlockEntry> parseBlockEntriesVSS115(List<String> blockLines) {
        List<ReportBlockEntry> results = new ArrayList<>();
        Pattern splitPattern = Pattern.compile("\\s{2,}");
        Pattern amountPattern = Pattern.compile("^[\\d,]+(?:\\.\\d+)?(?:CR|DB)?$");
        Pattern countPattern = Pattern.compile("^[\\d,]+$");

        for (String raw : blockLines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty()) continue;

            String[] parts = splitPattern.split(line);
            List<String> tokens = new ArrayList<>(Arrays.asList(parts));

            String label = "";
            String creditCount = "", creditAmount = "";
            String debitCount = "", debitAmount = "";
            String totalCount = "", totalAmount = "";

            BiFunction<List<String>, Pattern, String> popIfMatches = (list, pat) -> {
                if (list.isEmpty()) return "";
                String last = list.get(list.size() - 1).trim();
                if (pat.matcher(last).matches()) {
                    list.remove(list.size() - 1);
                    return last;
                }
                return "";
            };

            totalAmount = normalizeAmount(popIfMatches.apply(tokens, amountPattern));
            totalCount = popIfMatches.apply(tokens, countPattern);
            debitAmount = normalizeAmount(popIfMatches.apply(tokens, amountPattern));
            debitCount = popIfMatches.apply(tokens, countPattern);
            creditAmount = normalizeAmount(popIfMatches.apply(tokens, amountPattern));
            creditCount = popIfMatches.apply(tokens, countPattern);

            if (!tokens.isEmpty()) {
                label = String.join(" ", tokens).trim();
            }

            results.add(ReportBlockEntry.builder()
                    .label(label)
                    .creditCount(creditCount)
                    .creditAmount(creditAmount)
                    .debitCount(debitCount)
                    .debitAmount(debitAmount)
                    .totalCount(totalCount)
                    .totalAmount(totalAmount)
                    .build());
        }
        return results;
    }


    // --- Helpers ---
    private String normalizeAmount(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.isEmpty()) return "";
        Matcher suffixMatcher = Pattern.compile("([A-Za-z]+)$").matcher(s);
        String suffix = "";
        if (suffixMatcher.find()) {
            suffix = suffixMatcher.group(1);
            s = s.substring(0, suffixMatcher.start()).trim();
        }
        s = s.replace(",", "");
        return suffix.isEmpty() ? s : s + suffix;
    }

}
