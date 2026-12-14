package com.example.POC.entity;

import com.example.POC.enums.EscalationTeam;
import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.SettlementScope;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "sre_restriction_rules")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SreRestrictionRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String sre;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SettlementScope settlementScope;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParticipantRole participantRole;

    @Column(nullable = false)
    private boolean blockTransactionActivity;

    @Column(nullable = false)
    private boolean reviewFeeDebit;

    @Column(nullable = false)
    private boolean reviewFeeCredit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EscalationTeam escalationTeam;

    @Column(nullable = false)
    private LocalDate effectiveFrom;

    private LocalDate effectiveTo;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;
}