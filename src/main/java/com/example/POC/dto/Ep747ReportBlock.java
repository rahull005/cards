package com.example.POC.dto;


import java.util.List;

public record Ep747ReportBlock(

        String reportId,

        List<String> lines,

        boolean complete

) {

    public Ep747ReportBlock {

        lines = List.copyOf(lines);
    }

    public String content() {

        return String.join("\n", lines);
    }
}
