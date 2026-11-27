package com.eksad.timesheet.api.report;

import java.util.List;

public record TimesheetReportResponse(
        Long totalEntries,
        Long totalDurationMinutes,
        String totalDurationFormatted,
        List<TimesheetReportItem> items
) {

    public static TimesheetReportResponse from(List<TimesheetReportItem> items) {
        long totalEntries = items.stream()
                .mapToLong(TimesheetReportItem::entryCount)
                .sum();
        long totalDurationMinutes = items.stream()
                .mapToLong(TimesheetReportItem::totalDurationMinutes)
                .sum();
        return new TimesheetReportResponse(
                totalEntries,
                totalDurationMinutes,
                DurationFormatter.formatMinutes(totalDurationMinutes),
                items
        );
    }
}
