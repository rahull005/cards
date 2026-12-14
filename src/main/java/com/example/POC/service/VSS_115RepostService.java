package com.example.POC.service;


import com.example.POC.dto.ReportBlock;
import com.example.POC.dto.ReportBlockEntry;
import com.example.POC.entity.Report;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


@Service
public class VSS_115RepostService {

    private final ObjectMapper mapper;

    public VSS_115RepostService() {
        this.mapper = new ObjectMapper();
    }

    public Report parseReport(MultipartFile file) throws Exception {
        List<String> lines = readAllLines(file);

        Map<String, String> headers = extractHeaders(lines);
        List<ReportBlock> blocks = extractBlocks(lines);

        // NOTE: set reportJson as a List<ReportBlock> on Report (see note below)
        return Report.builder()
                .reportId(headers.getOrDefault("REPORT ID", ""))
                .reportingFor(headers.getOrDefault("REPORTING FOR", ""))
                .rollupTo(headers.getOrDefault("ROLLUP TO", ""))
                .fundsXferEntity(headers.getOrDefault("FUNDS XFER ENTITY", ""))
                .settlementCurrency(headers.getOrDefault("SETTLEMENT CURRENCY", ""))
                .fundsTransferAmount(headers.getOrDefault("FUNDS TRANSFER AMOUNT", ""))
                .procDate(headers.getOrDefault("PROC DATE", ""))
                .reportDate(headers.getOrDefault("REPORT DATE", ""))
                .pageNumber(headers.getOrDefault("PAGE", ""))
                .reportJson(blocks)   // <-- make Report.reportJson type = List<ReportBlock>
                .build();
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
        Pattern reportingForPattern = Pattern.compile("REPORTING FOR:\\s*(.+?)\\s{2,}.*PROC DATE:\\s*(\\S+)");
        Pattern rollupPattern = Pattern.compile("ROLLUP TO:\\s*(.+?)\\s{2,}.*REPORT DATE:\\s*(\\S+)");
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

            m = reportingForPattern.matcher(raw);
            if (m.find()) {
                headers.put("REPORTING FOR", m.group(1).trim());
                headers.put("PROC DATE", m.group(2).trim());
            }

            m = rollupPattern.matcher(raw);
            if (m.find()) {
                headers.put("ROLLUP TO", m.group(1).trim());
                headers.put("REPORT DATE", m.group(2).trim());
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

    // --- Block Extraction ---
    private List<ReportBlock> extractBlocks(List<String> lines) {
        List<ReportBlock> blocks = new ArrayList<>();

        Set<String> knownBlocks = Set.of(
                "ACQUIRER TRANSACTIONS",
                "ISSUER TRANSACTIONS",
                "OTHER TRANSACTIONS",
                "INTERCHANGE VALUE",
                "REIMBURSEMENT FEES",
                "VISA CHARGES",
                "TOTAL",
                "FINAL SETTLEMENT NET AMOUNT"
        );

        List<String> buffer = new ArrayList<>();
        String currentBlock = null;

        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;

            String uppercase = trimmed.replaceAll("\\s+", " ").toUpperCase();
            if (knownBlocks.contains(uppercase)) {
                if (currentBlock != null && !buffer.isEmpty()) {
                    blocks.add(buildBlock(currentBlock, buffer));
                    buffer.clear();
                }
                currentBlock = uppercase;
            } else if (currentBlock != null) {
                buffer.add(raw);
            }
        }

        if (currentBlock != null && !buffer.isEmpty()) {
            blocks.add(buildBlock(currentBlock, buffer));
        }

        // If nothing detected, fallback to single RAW block
        if (blocks.isEmpty()) {
            blocks.add(buildBlock("RAW", lines));
        }

        return blocks;
    }

    private ReportBlock buildBlock(String blockName, List<String> buffer) {
        List<ReportBlockEntry> entries = parseBlockEntries(buffer);
        return ReportBlock.builder().blockName(blockName).entries(entries).build();
    }

    // --- Block Entry Parsing (robust) ---
    private List<ReportBlockEntry> parseBlockEntries(List<String> blockLines) {
        List<ReportBlockEntry> results = new ArrayList<>();

        Pattern splitPattern = Pattern.compile("\\s{2,}"); // split on 2+ spaces
        Pattern amountPattern = Pattern.compile("^[\\d,]+(?:\\.\\d+)?(?:CR|DB)?$");
        Pattern countPattern = Pattern.compile("^[\\d,]+$");

        for (String raw : blockLines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty()) continue;

            // split by 2+ spaces to get tokens
            String[] parts = splitPattern.split(line);
            List<String> tokens = new ArrayList<>(Arrays.asList(parts));

            // Prepare fields (defaults to empty string)
            String label = "";
            String creditCount = "";
            String creditAmount = "";
            String debitCount = "";
            String debitAmount = "";
            String totalCount = "";
            String totalAmount = "";

            // Parse right-to-left in groups: total, debit, credit
            // helper to pop last item if matches a regex
            BiFunction<List<String>, Pattern, String> popIfMatches = (list, pat) -> {
                if (list.isEmpty()) return "";
                String last = list.get(list.size() - 1).trim();
                if (pat.matcher(last).matches()) {
                    list.remove(list.size() - 1);
                    return last;
                }
                return "";
            };

            // 1) total amount (always try first)
            String tok = popIfMatches.apply(tokens, amountPattern);
            if (!tok.isEmpty()) {
                totalAmount = normalizeAmount(tok);
                // maybe a total count before amount
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) totalCount = safeTrim(maybeCount);
            } else {
                // maybe only a count (rare)
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) totalCount = safeTrim(maybeCount);
            }

            // 2) debit (amount then optional count)
            tok = popIfMatches.apply(tokens, amountPattern);
            if (!tok.isEmpty()) {
                debitAmount = normalizeAmount(tok);
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) debitCount = safeTrim(maybeCount);
            } else {
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) debitCount = safeTrim(maybeCount);
            }

            // 3) credit (amount then optional count)
            tok = popIfMatches.apply(tokens, amountPattern);
            if (!tok.isEmpty()) {
                creditAmount = normalizeAmount(tok);
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) creditCount = safeTrim(maybeCount);
            } else {
                String maybeCount = popIfMatches.apply(tokens, countPattern);
                if (!maybeCount.isEmpty()) creditCount = safeTrim(maybeCount);
            }

            // Remaining tokens are label (join them back with single space)
            if (!tokens.isEmpty()) {
                label = String.join(" ", tokens).trim();
            } else {
                label = ""; // nothing left
            }

            // final safety: if label is empty but original line looked like a simple label-only, fallback to whole trimmed line
            if (label.isEmpty() && (creditAmount.isEmpty() && debitAmount.isEmpty() && totalAmount.isEmpty())) {
                label = line;
            }

            // Ensure no nulls
            results.add(ReportBlockEntry.builder()
                    .label(safeTrim(label))
                    .creditAmount(emptyIfNull(creditAmount))
                    .debitAmount(emptyIfNull(debitAmount))
                    .totalAmount(emptyIfNull(totalAmount))
                    .debitCount(emptyIfNull(debitCount))
                    .creditCount(emptyIfNull(creditCount))
                    .totalCount(emptyIfNull(totalCount))
                    .build());
        }
        return results;
    }

    private String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }

    private String emptyIfNull(String s) {
        return s == null ? "" : s;
    }

    private String normalizeAmount(String s) {
        if (s == null) return "";
        s = s.trim();
        if (s.isEmpty()) return "";
        // Keep suffix CR/DB if present
        Matcher suffixMatcher = Pattern.compile("([A-Za-z]+)$").matcher(s);
        String suffix = "";
        if (suffixMatcher.find()) {
            suffix = suffixMatcher.group(1);
            s = s.substring(0, suffixMatcher.start()).trim();
        }
        // remove commas
        s = s.replace(",", "");
        return suffix.isEmpty() ? s : s + suffix;
    }
}
