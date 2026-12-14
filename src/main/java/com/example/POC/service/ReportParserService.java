//package com.example.POC.service;
//
//
//import com.example.POC.dto.ReportBlock;
//import com.example.POC.dto.ReportBlockEntry;
//import com.example.POC.entity.Report;
//import com.example.POC.repository.SettlementReportRepository;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import org.springframework.stereotype.Service;
//import org.springframework.web.multipart.MultipartFile;
//
//import java.io.BufferedReader;
//import java.io.InputStreamReader;
//import java.nio.charset.StandardCharsets;
//import java.time.LocalDateTime;
//import java.util.*;
//import java.util.regex.Matcher;
//import java.util.regex.Pattern;
//import java.util.stream.Collectors;
//
//@Service
//public class ReportParserService {
//
//    private final SettlementReportRepository repo;
//    private final ObjectMapper mapper = new ObjectMapper();
//
//    public ReportParserService(SettlementReportRepository repo) {
//        this.repo = repo;
//    }
//
//    public Report parseAndSave(MultipartFile file) throws Exception {
//        List<String> lines = readAllLines(file);
//
//        Map<String, String> headers = extractHeaders(lines);
//        List<ReportBlock> blocks = extractBlocks(lines);
//
//        String json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(blocks);
//
//        Report report = Report.builder()
//                .reportId(headers.getOrDefault("REPORT ID", null))
//                .reportingFor(headers.getOrDefault("REPORTING FOR", null))
//                .rollupTo(headers.getOrDefault("ROLLUP TO", null))
//                .fundsXferEntity(headers.getOrDefault("FUNDS XFER ENTITY", null))
//                .settlementCurrency(headers.getOrDefault("SETTLEMENT CURRENCY", null))
//                .fundsTransferAmount(headers.getOrDefault("FUNDS TRANSFER AMOUNT", null))
//                .procDate(headers.getOrDefault("PROC DATE", null))
//                .reportDate(headers.getOrDefault("REPORT DATE", null))
//                .pageNumber(headers.getOrDefault("PAGE", null))
//                .reportJson(json)
//                .createdAt(LocalDateTime.now())
//                .build();
//
//        return repo.save(report);
//    }
//
//    private List<String> readAllLines(MultipartFile file) throws Exception {
//        BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8));
//        return reader.lines().collect(Collectors.toList());
//    }
//
//    private Map<String, String> extractHeaders(List<String> lines) {
//        Map<String, String> headers = new HashMap<>();
//        // Patterns for headers
//        Pattern reportIdPattern = Pattern.compile("REPORT ID:\\s*(\\S+)");
//        Pattern reportingForPattern = Pattern.compile("REPORTING FOR:\\s*(\\S+)(.*\\bPROC DATE:\\s*(\\S+))?");
//        Pattern reportingForPattern2 = Pattern.compile("REPORTING FOR:\\s*(.+?)\\s{2,}(.+?)\\s{2,}PROC DATE:\\s*(\\S+)");
//        Pattern rollupPattern = Pattern.compile("ROLLUP TO:\\s*(.+?)\\s{2,}(.+?)\\s{2,}REPORT DATE:\\s*(\\S+)");
//        Pattern fundsXferPattern = Pattern.compile("FUNDS XFER ENTITY:\\s*(.+)");
//        Pattern settlementCurrencyPattern = Pattern.compile("SETTLEMENT CURRENCY:\\s*(\\S+)");
//        Pattern fundsTransferAmountPattern = Pattern.compile("FUNDS TRANSFER AMOUNT:\\s*([\\d,\\.]+\\S*)");
//        Pattern procDatePattern = Pattern.compile("PROC DATE:\\s*(\\S+)");
//        Pattern reportDatePattern = Pattern.compile("REPORT DATE:\\s*(\\S+)");
//        Pattern pagePattern = Pattern.compile("PAGE:\\s*(\\S+)");
//
//        for (String raw : lines) {
//            String line = raw.trim();
//            if (line.isEmpty()) continue;
//
//            Matcher m;
//
//            m = reportIdPattern.matcher(line);
//            if (m.find()) {
//                headers.put("REPORT ID", m.group(1));
//            }
//
//            m = reportingForPattern2.matcher(raw);
//            if (m.find()) {
//                headers.put("REPORTING FOR", m.group(1).trim());
//                // we ignore the middle column (e.g. bank name) but you can capture if needed
//                headers.put("PROC DATE", m.group(3).trim());
//            } else {
//                m = reportingForPattern.matcher(line);
//                if (m.find() && !headers.containsKey("REPORTING FOR")) {
//                    headers.put("REPORTING FOR", m.group(1));
//                    if (m.group(3)!=null) headers.put("PROC DATE", m.group(3));
//                }
//            }
//
//            m = rollupPattern.matcher(raw);
//            if (m.find()) {
//                headers.put("ROLLUP TO", m.group(1).trim());
//                headers.put("REPORT DATE", m.group(3).trim());
//            }
//
//            m = fundsXferPattern.matcher(line);
//            if (m.find()) {
//                headers.put("FUNDS XFER ENTITY", m.group(1).trim());
//            }
//
//            m = settlementCurrencyPattern.matcher(line);
//            if (m.find()) headers.put("SETTLEMENT CURRENCY", m.group(1));
//
//            m = fundsTransferAmountPattern.matcher(line);
//            if (m.find()) headers.put("FUNDS TRANSFER AMOUNT", m.group(1));
//
//            m = procDatePattern.matcher(line);
//            if (m.find()) headers.put("PROC DATE", m.group(1));
//
//            m = reportDatePattern.matcher(line);
//            if (m.find()) headers.put("REPORT DATE", m.group(1));
//
//            m = pagePattern.matcher(line);
//            if (m.find()) headers.put("PAGE", m.group(1));
//        }
//
//        return headers;
//    }
//
//    private List<ReportBlock> extractBlocks(List<String> lines) {
//        List<ReportBlock> blocks = new ArrayList<>();
//
//        // Identify block headers: uppercase words with spaces, e.g. "INTERCHANGE VALUE", "REIMBURSEMENT FEES"
//        Pattern blockHeaderPattern = Pattern.compile("^[A-Z][A-Z\\s]+$");
//        Set<String> knownBlocks = Set.of(
//                "INTERCHANGE VALUE", "REIMBURSEMENT FEES", "VISA CHARGES", "TOTAL", "NET SETTLEMENT AMOUNT"
//        );
//
//        List<String> buffer = new ArrayList<>();
//        String currentBlock = null;
//        for (int i=0; i < lines.size(); i++) {
//            String raw = lines.get(i);
//            String trimmed = raw.trim();
//            // detect block header if exact match to known blocks or all caps and short
//            String uppercase = trimmed.replaceAll("\\s+", " ").toUpperCase();
//            if (knownBlocks.contains(uppercase) || (trimmed.length() < 50 && trimmed.equals(uppercase) && trimmed.matches("[A-Z0-9 &]+"))) {
//                if (currentBlock != null && !buffer.isEmpty()) {
//                    List<ReportBlockEntry> entries = parseBlockEntries(buffer);
//                    blocks.add(ReportBlock.builder().blockName(currentBlock).entries(entries).build());
//                    buffer.clear();
//                }
//                currentBlock = uppercase;
//                continue;
//            }
//
//            // some headers might appear with preceding spaces, detect e.g. "INTERCHANGE VALUE"
//            if (currentBlock != null) {
//                // stop if another major header line or completely blank big gap? we handle by known blocks
//                if (!trimmed.isEmpty()) buffer.add(raw);
//                else buffer.add(raw);
//            }
//        }
//
//        // flush last
//        if (currentBlock != null && !buffer.isEmpty()) {
//            List<ReportBlockEntry> entries = parseBlockEntries(buffer);
//            blocks.add(ReportBlock.builder().blockName(currentBlock).entries(entries).build());
//        } else {
//            // fallback: if no blocks were detected, parse the whole file into a fallback block
//            List<ReportBlockEntry> entries = parseBlockEntries(lines);
//            blocks.add(ReportBlock.builder().blockName("RAW").entries(entries).build());
//        }
//
//        return blocks;
//    }
//
//    private List<ReportBlockEntry> parseBlockEntries(List<String> blockLines) {
//        List<ReportBlockEntry> results = new ArrayList<>();
//        // Each relevant data line often follows the pattern:
//        // <LABEL>   <COUNT>   <CREDIT AMOUNT>   <DEBIT AMOUNT>   <TOTAL AMOUNT>
//        // values are separated by variable spaces. We'll use a regex to capture label then up to 4 numeric groups.
//        Pattern linePattern = Pattern.compile("^\\s*([A-Z0-9 \\-\\(\\)\\/&]+?)\\s{2,}([\\d,]+)?\\s{2,}([\\d,\\.]+\\S*)?\\s{2,}([\\d,\\.]+\\S*)?\\s{2,}([\\d,\\.]+\\S*)?\\s*$");
//        for (String raw : blockLines) {
//            String line = raw.trim();
//            if (line.isEmpty()) continue;
//
//            Matcher m = linePattern.matcher(raw);
//            if (m.find()) {
//                String label = Optional.ofNullable(m.group(1)).map(String::trim).orElse("");
//                String count = Optional.ofNullable(m.group(2)).map(String::trim).orElse("");
//                String creditAmount = Optional.ofNullable(m.group(3)).map(String::trim).orElse("");
//                String debitAmount = Optional.ofNullable(m.group(4)).map(String::trim).orElse("");
//                String totalAmount = Optional.ofNullable(m.group(5)).map(String::trim).orElse("");
//
//                // Normalize amounts: remove spaces, keep suffix CR/DB if present, remove commas
//                creditAmount = normalizeAmount(creditAmount);
//                debitAmount = normalizeAmount(debitAmount);
//                totalAmount = normalizeAmount(totalAmount);
//
//                results.add(ReportBlockEntry.builder()
//                        .label(label)
//                        .count(count)
//                        .creditAmount(creditAmount)
//                        .debitAmount(debitAmount)
//                        .totalAmount(totalAmount)
//                        .build());
//            } else {
//                // If it doesn't match pattern, put entire line as label so nothing is lost
//                results.add(ReportBlockEntry.builder()
//                        .label(line)
//                        .count("")
//                        .creditAmount("")
//                        .debitAmount("")
//                        .totalAmount("")
//                        .build());
//            }
//        }
//        return results;
//    }
//
//    private String normalizeAmount(String s) {
//        if (s == null) return "";
//        s = s.trim();
//        if (s.isEmpty()) return "";
//        String suffix = "";
//        Matcher suffixMatcher = Pattern.compile("([A-Za-z]+)$").matcher(s);
//        if (suffixMatcher.find()) {
//            suffix = suffixMatcher.group(1);
//            s = s.substring(0, suffixMatcher.start()).trim();
//        }
//        s = s.replaceAll(",", "");
//        if (!suffix.isEmpty()) s = s + suffix;
//        return s;
//    }
//}
