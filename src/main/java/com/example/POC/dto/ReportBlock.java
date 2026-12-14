package com.example.POC.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportBlock {
    private String blockName; // e.g. "INTERCHANGE VALUE"
    private List<ReportBlockEntry> entries;
}