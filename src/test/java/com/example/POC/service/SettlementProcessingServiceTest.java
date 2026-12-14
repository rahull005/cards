package com.example.POC.service;

import com.example.POC.dto.FinancialAmount;
import com.example.POC.dto.SettlementProcessingResponse;
import com.example.POC.dto.SettlementSummary;
import com.example.POC.dto.Vss110Report;
import com.example.POC.entity.SreMapping;
import com.example.POC.entity.SreRestrictionRule;
import com.example.POC.enums.*;
import com.example.POC.repository.SettlementExceptionRepository;
import com.example.POC.repository.SreMappingRepository;
import com.example.POC.repository.SreRestrictionRuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.mock.web.MockMultipartFile;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SettlementProcessingServiceTest {
    @Mock
    private SreMappingRepository mappingRepository;
    @Mock
    private SreRestrictionRuleRepository ruleRepository;
    @Mock
    private SettlementExceptionRepository exceptionRepository;

    private Vss110ParserService parserService;
    private SettlementProcessingService processingService;
    private String sample;

    @BeforeEach
    void setUp() throws Exception {
        parserService = new Vss110ParserService(new Ep747FileReader());
        processingService = new SettlementProcessingService(
                parserService,
                new SettlementCalculationService(),
                mappingRepository,
                new SreRestrictionService(ruleRepository),
                exceptionRepository);
        sample = java.nio.file.Files.readString(java.nio.file.Path.of("sample-vss110.txt"));
    }

    @Test
    void feeDebitOnlyIsAllowedAndReconciles() {
        configureMapping();

        List<SettlementProcessingResponse> responses = process(sample);

        assertEquals(1, responses.size());
        assertEquals(RestrictionStatus.ALLOWED, responses.get(0).restriction().status());
        assertTrue(responses.get(0).settlement().reconciled());
        assertTrue(responses.get(0).eligibleForJournalPreparation());
        verifyNoInteractions(exceptionRepository);
    }

    @Test
    void internationalInterchangeActivityIsBlockedAndRecorded() {
        configureMapping();
        configureRule(true, false, true, null);
        String transactionReport = sample
                .replaceFirst("TOTAL ISSUER\\s+0\\s+0\\.00\\s+0\\.00\\s+0\\.00",
                        "TOTAL ISSUER    1    10.00    0.00    10.00CR")
                .replace("NET SETTLEMENT AMOUNT    0.00    5.00    5.00DB",
                        "NET SETTLEMENT AMOUNT    10.00    5.00    5.00CR");
        transactionReport = replaceLast(
                transactionReport,
                "TOTAL ISSUER      0.00    5.00    5.00DB",
                "TOTAL ISSUER      10.00    5.00    5.00CR");

        List<SettlementProcessingResponse> responses = process(transactionReport);

        assertEquals(1, responses.size());
        assertEquals(RestrictionStatus.BLOCKED, responses.get(0).restriction().status());
        assertEquals(EscalationTeam.CHARGEBACK, responses.get(0).restriction().escalationTeam());
        assertEquals("Restricted SRE contains transaction activity",
                responses.get(0).restriction().reason());
        assertFalse(responses.get(0).eligibleForJournalPreparation());
        verify(exceptionRepository).insertIfAbsent(anyString(), eq("TEST000895"), eq("VSS-110"),
                any(), eq("USD"), eq("INTERNATIONAL"), eq("ISSUER"),
                eq("BLOCKED"), eq("CHARGEBACK"), anyString());
    }

    @Test
    void feeCreditRequiresReview() {
        configureMapping();
        configureRule(true, false, true, null);
        String creditReport = sample
                .replaceFirst("TOTAL ISSUER\\s+0\\.00\\s+5\\.00\\s+5\\.00DB",
                        "TOTAL ISSUER    5.00    0.00    5.00CR")
                .replace("TOTAL ISSUER      0.00    5.00    5.00DB",
                        "TOTAL ISSUER      5.00    0.00    5.00CR")
                .replace("NET SETTLEMENT AMOUNT    0.00    5.00    5.00DB",
                        "NET SETTLEMENT AMOUNT    5.00    0.00    5.00CR");

        List<SettlementProcessingResponse> responses = process(creditReport);

        assertEquals(RestrictionStatus.REVIEW_REQUIRED, responses.get(0).restriction().status());
        assertEquals("Restricted SRE contains reimbursement fee credit",
                responses.get(0).restriction().reason());
    }

    @Test
    void unknownSreMappingRequiresReview() {
        when(mappingRepository.findBySreAndActiveTrue("TEST000895")).thenReturn(Optional.empty());

        List<SettlementProcessingResponse> responses = process(sample);

        assertEquals(1, responses.size());
        assertEquals(RestrictionStatus.REVIEW_REQUIRED, responses.get(0).restriction().status());
        assertEquals("Unknown or inactive SRE mapping", responses.get(0).restriction().reason());
    }

    @Test
    void expiredRuleDoesNotRestrict() {
        configureMapping();
        configureRule(true, true, true, LocalDate.of(2026, 10, 4));

        List<SettlementProcessingResponse> responses = process(sample);

        assertEquals(RestrictionStatus.ALLOWED, responses.get(0).restriction().status());
        verifyNoInteractions(exceptionRepository);
    }

    @Test
    void inactiveRestrictionIsNotApplied() {
        configureMapping();
        when(ruleRepository.findBySreAndCurrencyAndSettlementScopeAndParticipantRoleAndActiveTrue(
                "TEST000895", "USD", SettlementScope.INTERNATIONAL, ParticipantRole.ISSUER))
                .thenReturn(List.of());

        List<SettlementProcessingResponse> responses = process(sample);

        assertEquals(RestrictionStatus.ALLOWED, responses.get(0).restriction().status());
        verifyNoInteractions(exceptionRepository);
    }

    @Test
    void nationalSettlementDoesNotMatchInternationalRule() {
        configureMapping();
        when(ruleRepository.findBySreAndCurrencyAndSettlementScopeAndParticipantRoleAndActiveTrue(
                "TEST000895", "USD", SettlementScope.NATIONAL, ParticipantRole.ISSUER))
                .thenReturn(List.of());
        String nationalReport = sample.replace("INTERNATIONAL SETTLEMENT SERVICE",
                "NATIONAL SETTLEMENT SERVICE");

        List<SettlementProcessingResponse> responses = process(nationalReport);

        assertEquals(RestrictionStatus.ALLOWED, responses.get(0).restriction().status());
    }

    @Test
    void noFinancialActivityCreatesNoResponseOrException() {
        configureMapping();
        String noActivity = sample
                .replace("TOTAL ISSUER      0.00    5.00    5.00DB",
                        "TOTAL ISSUER      0.00    0.00    0.00")
                .replace("NET SETTLEMENT AMOUNT    0.00    5.00    5.00DB",
                        "NET SETTLEMENT AMOUNT    0.00    0.00    0.00");

        assertTrue(process(noActivity).isEmpty());
        verifyNoInteractions(exceptionRepository);
    }

    @Test
    void financialMismatchRequiresReview() {
        configureMapping();
        String mismatchedReport = replaceLast(
                sample,
                "TOTAL ISSUER      0.00    5.00    5.00DB",
                "TOTAL ISSUER      0.00    6.00    6.00DB");

        List<SettlementProcessingResponse> responses = process(mismatchedReport);

        assertEquals(RestrictionStatus.REVIEW_REQUIRED, responses.get(0).restriction().status());
        assertEquals("Report financial reconciliation failed",
                responses.get(0).restriction().reason());
    }

    @Test
    void repeatedExceptionUsesSameIdempotencyKey() {
        configureMapping();
        configureRule(true, false, true, null);
        String transactionReport = sample
                .replaceFirst("TOTAL ISSUER\\s+0\\s+0\\.00\\s+0\\.00\\s+0\\.00",
                        "TOTAL ISSUER    1    10.00    0.00    10.00CR")
                .replace("NET SETTLEMENT AMOUNT    0.00    5.00    5.00DB",
                        "NET SETTLEMENT AMOUNT    10.00    5.00    5.00CR");
        transactionReport = replaceLast(
                transactionReport,
                "TOTAL ISSUER      0.00    5.00    5.00DB",
                "TOTAL ISSUER      10.00    5.00    5.00CR");

        process(transactionReport);
        process(transactionReport);

        ArgumentCaptor<String> eventKeys = ArgumentCaptor.forClass(String.class);
        verify(exceptionRepository, times(2)).insertIfAbsent(
                eventKeys.capture(), anyString(), anyString(), any(), anyString(),
                anyString(), anyString(), anyString(), anyString(), anyString());
        assertEquals(eventKeys.getAllValues().get(0), eventKeys.getAllValues().get(1));
    }

    private void configureMapping() {
        when(mappingRepository.findBySreAndActiveTrue("TEST000895"))
                .thenReturn(Optional.of(SreMapping.builder()
                        .sre("TEST000895")
                        .productName("Test Debit Card")
                        .branchCode("201")
                        .cardType(CardType.DEBIT)
                        .participantRole(ParticipantRole.ISSUER)
                        .active(true)
                        .summarySre(false)
                        .build()));
    }

    private void configureRule(
            boolean blockTransactions,
            boolean reviewFeeDebit,
            boolean reviewFeeCredit,
            LocalDate effectiveTo) {
        when(ruleRepository.findBySreAndCurrencyAndSettlementScopeAndParticipantRoleAndActiveTrue(
                "TEST000895", "USD", SettlementScope.INTERNATIONAL, ParticipantRole.ISSUER))
                .thenReturn(List.of(SreRestrictionRule.builder()
                        .sre("TEST000895")
                        .currency("USD")
                        .settlementScope(SettlementScope.INTERNATIONAL)
                        .participantRole(ParticipantRole.ISSUER)
                        .blockTransactionActivity(blockTransactions)
                        .reviewFeeDebit(reviewFeeDebit)
                        .reviewFeeCredit(reviewFeeCredit)
                        .escalationTeam(EscalationTeam.CHARGEBACK)
                        .effectiveFrom(LocalDate.of(2026, 1, 1))
                        .effectiveTo(effectiveTo)
                        .active(true)
                        .build()));
    }

    private List<SettlementProcessingResponse> process(String content) {
        return processingService.process(new MockMultipartFile(
                "file", "sample-vss110.txt", "text/plain", content.getBytes()));
    }

    private String replaceLast(String content, String target, String replacement) {
        int index = content.lastIndexOf(target);
        assertTrue(index >= 0, "Fixture line not found: " + target);
        return content.substring(0, index)
                + replacement
                + content.substring(index + target.length());
    }
}
