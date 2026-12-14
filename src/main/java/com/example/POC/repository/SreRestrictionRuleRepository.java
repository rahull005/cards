package com.example.POC.repository;

import com.example.POC.entity.SreRestrictionRule;
import com.example.POC.enums.ParticipantRole;
import com.example.POC.enums.SettlementScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SreRestrictionRuleRepository
        extends JpaRepository<SreRestrictionRule, Long> {

    List<SreRestrictionRule>
    findBySreAndCurrencyAndSettlementScopeAndParticipantRoleAndActiveTrue(

            String sre,

            String currency,

            SettlementScope settlementScope,

            ParticipantRole participantRole
    );
}