package com.example.POC.entity;

import com.example.POC.enums.EscalationTeam;
import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.RestrictionStatus;
import com.example.POC.enums.SettlementScope;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "settlement_exceptions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_settlement_exception",
                columnNames = "event_key"
        )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettlementException {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            name = "event_key",
            nullable = false,
            length = 64
    )
    private String eventKey;

    @Column(nullable = false)
    private String sre;

    @Column(nullable = false)
    private String reportId;

    @Column(nullable = false)
    private LocalDate processingDate;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SettlementScope settlementScope;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParticipantRole participantRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RestrictionStatus restrictionStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EscalationTeam escalationTeam;

    @Column(nullable = false, length = 500)
    private String reason;

    @Builder.Default
    @Column(nullable = false)
    private String status = "OPEN";

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {

        if (createdAt == null) {

            createdAt = Instant.now();
        }
    }
}