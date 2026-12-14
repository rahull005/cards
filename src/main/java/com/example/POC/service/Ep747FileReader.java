package com.example.POC.service;

import com.example.POC.dto.Ep747ReportBlock;
import com.example.POC.exception.ReportParsingException;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class Ep747FileReader {

    private static final Pattern REPORT_HEADER =
            Pattern.compile(
                    "^\\s*\\*?\\s*REPORT ID:\\s*([A-Z0-9-]+)"
            );

    private static final Pattern PAGE_PATTERN =
            Pattern.compile(
                    "\\bPAGE:\\s*(\\d+)"
            );

    private static final Pattern REPORT_END =
            Pattern.compile(
                    "\\*+\\s*END OF\\s+([A-Z0-9-]+)\\s+REPORT\\s*\\*+"
            );

    public List<Ep747ReportBlock> read(
            MultipartFile file
    ) {

        if (file == null || file.isEmpty()) {

            throw new ReportParsingException(
                    "EP747 file is empty"
            );
        }

        List<Ep747ReportBlock> reports =
                new ArrayList<>();

        List<String> currentLines =
                new ArrayList<>();

        String currentReportId = null;

        int currentPage = 0;

        try (BufferedReader reader =
                     new BufferedReader(
                             new InputStreamReader(
                                     file.getInputStream(),
                                     StandardCharsets.UTF_8
                             )
                     )) {

            String rawLine;

            while ((rawLine = reader.readLine()) != null) {

                String[] normalizedLines =
                        rawLine.replace("\uFEFF", "")
                                .split("\\f", -1);

                for (String line : normalizedLines) {

                    Matcher headerMatcher =
                            REPORT_HEADER.matcher(line);

                    if (headerMatcher.find()) {

                        String nextReportId =
                                headerMatcher.group(1);

                        int nextPage =
                                extractPageNumber(line);

                        boolean continuation =

                                currentReportId != null

                                        && currentReportId.equals(
                                        nextReportId
                                )

                                        && nextPage > 1

                                        && nextPage == currentPage + 1;

                        if (!continuation) {

                            if (currentReportId != null
                                    && !currentLines.isEmpty()) {

                                reports.add(
                                        new Ep747ReportBlock(
                                                currentReportId,
                                                currentLines,
                                                false
                                        )
                                );
                            }

                            currentLines = new ArrayList<>();

                            currentReportId = nextReportId;
                        }

                        currentPage = nextPage;
                    }

                    if (currentReportId == null) {

                        continue;
                    }

                    currentLines.add(line);

                    Matcher endMatcher =
                            REPORT_END.matcher(line);

                    if (endMatcher.find()) {

                        String endReportId =
                                endMatcher.group(1);

                        if (!currentReportId.equals(
                                endReportId
                        )) {

                            throw new ReportParsingException(
                                    "Report header and end marker mismatch"
                            );
                        }

                        reports.add(
                                new Ep747ReportBlock(
                                        currentReportId,
                                        currentLines,
                                        true
                                )
                        );

                        currentLines = new ArrayList<>();

                        currentReportId = null;

                        currentPage = 0;
                    }
                }
            }

            if (currentReportId != null
                    && !currentLines.isEmpty()) {

                reports.add(
                        new Ep747ReportBlock(
                                currentReportId,
                                currentLines,
                                false
                        )
                );
            }

        } catch (IOException exception) {

            throw new ReportParsingException(
                    "Unable to read EP747 file",
                    exception
            );
        }

        if (reports.isEmpty()) {

            throw new ReportParsingException(
                    "No Visa reports found in EP747 file"
            );
        }

        return List.copyOf(reports);
    }

    private int extractPageNumber(
            String line
    ) {

        Matcher matcher =
                PAGE_PATTERN.matcher(line);

        if (matcher.find()) {

            return Integer.parseInt(
                    matcher.group(1)
            );
        }

        return 1;
    }
}