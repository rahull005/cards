package com.example.POC.repository;

import com.example.POC.entity.SettlementException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface SettlementExceptionRepository
        extends JpaRepository<SettlementException, Long> {

    List<SettlementException> findByStatus(
            String status
    );

    @Modifying
    @Query(value = """
            INSERT INTO settlement_exceptions (
                event_key,
                sre,
                report_id,
                processing_date,
                currency,
                settlement_scope,
                participant_role,
                restriction_status,
                escalation_team,
                reason,
                status,
                created_at
            )
            VALUES (
                :eventKey,
                :sre,
                :reportId,
                :processingDate,
                :currency,
                :scope,
                :role,
                :restrictionStatus,
                :team,
                :reason,
                'OPEN',
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (event_key) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(

            @Param("eventKey")
            String eventKey,

            @Param("sre")
            String sre,

            @Param("reportId")
            String reportId,

            @Param("processingDate")
            LocalDate processingDate,

            @Param("currency")
            String currency,

            @Param("scope")
            String scope,

            @Param("role")
            String role,

            @Param("restrictionStatus")
            String restrictionStatus,

            @Param("team")
            String team,

            @Param("reason")
            String reason
    );
}