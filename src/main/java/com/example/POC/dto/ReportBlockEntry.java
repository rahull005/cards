package com.example.POC.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportBlockEntry {
    private String label;
    private String count;
    private String creditAmount;
    private String debitAmount;
    private String totalAmount;
    private String debitCount;
    private String creditCount;
    private String totalCount;
}
