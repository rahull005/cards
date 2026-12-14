package com.example.POC.service;

import com.example.POC.dto.FinancialAmount;
import com.example.POC.dto.Vss110Report;
import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.ReportSection;
import com.example.POC.enums.SettlementScope;
import com.example.POC.exception.ReportParsingException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class Vss110ParserServiceTest {
    private final Vss110ParserService parserService =
            new Vss110ParserService(new Ep747FileReader());

    @Test
    void parsesSampleAndFeeRowsWithoutTransactionCounts() throws IOException {
        Vss110Report report = parse(sample());

        assertEquals("VSS-110", report.reportId());
        assertEquals("TEST000895", report.sre());
        assertEquals(SettlementScope.INTERNATIONAL, report.settlementScope());
        assertEquals("USD", report.settlementCurrency());

        FinancialAmount fees = report.getAmount(
                ReportSection.REIMBURSEMENT_FEES, ParticipantRole.ISSUER);
        assertNull(fees.count());
        assertEquals(0, fees.creditAmount().signum());
        assertEquals("5.00", fees.debitAmount().toPlainString());
        assertEquals("-5.00", fees.reportedNetAmount().toPlainString());
    }

    @Test
    void parsesMultipleReportsAndAsteriskReportIdHeader() throws IOException {
        String report = sample();
        String multipleReports = report.replaceFirst("REPORT ID:", "*REPORT ID:")
                + "\n"
                + report.replace("TEST000895", "TEST000896")
                        .replace("REPORT ID: VSS-110", "*REPORT ID: VSS-110");

        var reports = parserService.parseReports(upload(multipleReports));

        assertEquals(2, reports.size());
        assertEquals("TEST000895", reports.get(0).sre());
        assertEquals("TEST000896", reports.get(1).sre());
    }

    @Test
    void convertsCreditAndDebitNetSuffixesToSignedAmounts() throws IOException {
        String creditReport = sample()
                .replace("TOTAL ISSUER      0.00    5.00    5.00DB",
                        "TOTAL ISSUER      5.00    0.00    5.00CR")
                .replace("TOTAL ISSUER      0.00    5.00    5.00DB",
                        "TOTAL ISSUER      5.00    0.00    5.00CR")
                .replace("NET SETTLEMENT AMOUNT    0.00    5.00    5.00DB",
                        "NET SETTLEMENT AMOUNT    5.00    0.00    5.00CR");

        Vss110Report report = parse(creditReport);

        assertEquals("5.00", report.getAmount(
                ReportSection.REIMBURSEMENT_FEES,
                ParticipantRole.ISSUER).reportedNetAmount().toPlainString());
        assertEquals("5.00", report.netSettlementAmount().reportedNetAmount().toPlainString());
    }

    @Test
    void rejectsInputWithoutVss110Report() {
        assertThrows(ReportParsingException.class,
                () -> parserService.parseReports(upload("REPORT ID: VSS-115\n")));
    }

    private Vss110Report parse(String content) {
        return parserService.parseReports(upload(content)).get(0);
    }

    private MockMultipartFile upload(String content) {
        return new MockMultipartFile(
                "file", "sample-vss110.txt", "text/plain", content.getBytes());
    }

    private String sample() throws IOException {
        return Files.readString(Path.of("sample-vss110.txt"));
    }
}
