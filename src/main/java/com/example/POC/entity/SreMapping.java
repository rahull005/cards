package com.example.POC.entity;

import com.example.POC.enums.CardType;
import com.example.POC.enums.ParticipantRole;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "sre_mappings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SreMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
            nullable = false,
            unique = true,
            length = 30
    )
    private String sre;

    @Column(nullable = false, length = 100)
    private String productName;

    @Column(length = 10)
    private String branchCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardType cardType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParticipantRole participantRole;

    @Builder.Default
    @Column(nullable = false)
    private boolean summarySre = false;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;
}