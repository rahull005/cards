package com.example.POC.controller;

import com.example.POC.dto.SettlementProcessingResponse;
import com.example.POC.dto.Vss110Report;
import com.example.POC.entity.Report;
import com.example.POC.entity.SettlementException;
import com.example.POC.repository.SettlementExceptionRepository;
import com.example.POC.service.SettlementProcessingService;
import com.example.POC.service.UnifiedReportParserService;
import com.example.POC.service.UnifiedReportParserService1;
import com.example.POC.service.Vss110ParserService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final UnifiedReportParserService
            unifiedReportParserService;

    private final UnifiedReportParserService1
            unifiedReportParserService1;

    private final Vss110ParserService
            vss110ParserService;

    private final SettlementProcessingService
            settlementProcessingService;

    private final SettlementExceptionRepository
            settlementExceptionRepository;

    @PostMapping("/parse")
    public Report parseReport(

            @RequestParam("file")
            MultipartFile file

    ) throws Exception {

        return unifiedReportParserService
                .parseReport(file);
    }

    @PostMapping("/parse1")
    public List<Report> parseReports(

            @RequestParam("file")
            MultipartFile file

    ) throws Exception {

        return unifiedReportParserService1
                .parseReports(file);
    }

    @PostMapping("/parseById")
    public List<Report> parseById(

            @RequestParam("file")
            MultipartFile file,

            @RequestParam("reportId")
            String reportId

    ) throws Exception {

        return unifiedReportParserService1
                .parseReports(file)
                .stream()
                .filter(report ->
                        reportId.equalsIgnoreCase(
                                report.getReportId()
                        )
                )
                .toList();
    }

    @PostMapping("/vss110/parse")
    public List<Vss110Report> parseVss110(

            @RequestParam("file")
            MultipartFile file
    ) {

        return vss110ParserService.parseReports(file);
    }

    @PostMapping("/vss110/process")
    public List<SettlementProcessingResponse> process(

            @RequestParam("file")
            MultipartFile file
    ) {

        return settlementProcessingService.process(file);
    }

    @GetMapping("/exceptions")
    public List<SettlementException> getExceptions(

            @RequestParam(defaultValue = "OPEN")
            String status
    ) {

        return settlementExceptionRepository
                .findByStatus(status);
    }
}