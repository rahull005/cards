package com.example.POC.controller;

import com.example.POC.dto.Ep747ReportBlock;
import com.example.POC.dto.Vss110Report;

import com.example.POC.service.Ep747FileReader;
import com.example.POC.service.Vss110ParserService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ep747")
@RequiredArgsConstructor
public class Ep747Controller {

    private final Ep747FileReader ep747FileReader;

    private final Vss110ParserService vss110ParserService;

    @PostMapping("/summary")
    public Map<String, Object> getFileSummary(

            @RequestParam("file")
            MultipartFile file

    ) {

        List<Ep747ReportBlock> reports =
                ep747FileReader.read(file);

        Map<String, Long> reportCounts =
                reports.stream()
                        .collect(
                                Collectors.groupingBy(

                                        Ep747ReportBlock::reportId,

                                        TreeMap::new,

                                        Collectors.counting()
                                )
                        );

        long completeReports =
                reports.stream()
                        .filter(Ep747ReportBlock::complete)
                        .count();

        Map<String, Object> response =
                new LinkedHashMap<>();

        response.put(
                "fileName",
                file.getOriginalFilename()
        );

        response.put(
                "fileSize",
                file.getSize()
        );

        response.put(
                "totalReportBlocks",
                reports.size()
        );

        response.put(
                "completeReportBlocks",
                completeReports
        );

        response.put(
                "reportTypes",
                reportCounts
        );

        return response;
    }

    @PostMapping("/vss110")
    public List<Vss110Report> parseVss110(

            @RequestParam("file")
            MultipartFile file

    ) {

        return vss110ParserService.parseReports(file);
    }

    @PostMapping("/vss110/filter")
    public List<Vss110Report> filterVss110(

            @RequestParam("file")
            MultipartFile file,

            @RequestParam(
                    value = "currency",
                    required = false
            )
            String currency,

            @RequestParam(
                    value = "sre",
                    required = false
            )
            String sre

    ) {

        return vss110ParserService
                .parseReports(file)
                .stream()

                .filter(report ->

                        currency == null

                                || currency.isBlank()

                                || currency.equalsIgnoreCase(
                                report.settlementCurrency()
                        )
                )

                .filter(report ->

                        sre == null

                                || sre.isBlank()

                                || sre.equals(report.sre())
                )

                .toList();
    }
}