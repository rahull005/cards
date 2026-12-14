package com.example.POC.dto;

import com.example.POC.enums.EscalationTeam;
import com.example.POC.enums.RestrictionStatus;

public record RestrictionResult(

        RestrictionStatus status,

        EscalationTeam escalationTeam,

        String reason

) {

    public static RestrictionResult allowed() {

        return new RestrictionResult(
                RestrictionStatus.ALLOWED,
                null,
                "No applicable restriction"
        );
    }

    public static RestrictionResult blocked(
            EscalationTeam team,
            String reason
    ) {

        return new RestrictionResult(
                RestrictionStatus.BLOCKED,
                team,
                reason
        );
    }

    public static RestrictionResult reviewRequired(
            EscalationTeam team,
            String reason
    ) {

        return new RestrictionResult(
                RestrictionStatus.REVIEW_REQUIRED,
                team,
                reason
        );
    }
}