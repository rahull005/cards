package com.example.POC.entity;


import com.example.POC.dto.ReportBlock;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Report {


    @Id
    private String reportId;

    private String reportingFor;

    private String rollupTo;

    private String fundsXferEntity;
    private String settlementCurrency;

    private String fundsTransferAmount;
    private String procDate;

    private String reportDate;

    private String pageNumber;

//    @Lob
//    @Column(name = "report_json", columnDefinition = "LONGTEXT")
//    private String reportJson;

    private List<ReportBlock> reportJson;



}
