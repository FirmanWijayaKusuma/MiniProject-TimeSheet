package com.eksad.timesheet.api.report;

import com.eksad.timesheet.persistence.repository.TimesheetReportProjection;

public record TimesheetReportItem(
        Long userId,
        String userName,
        Long projectId,
        String projectCode,
        String projectName,
        Long entryCount,
        Long totalDurationMinutes,
        String totalDurationFormatted
) {

    public static TimesheetReportItem from(TimesheetReportProjection row) {
        return new TimesheetReportItem(
                row.getUserId(),
                row.getUserName(),
                row.getProjectId(),
                row.getProjectCode(),
                row.getProjectName(),
                row.getEntryCount(),
                row.getTotalDurationMinutes(),
                DurationFormatter.formatMinutes(row.getTotalDurationMinutes())
        );
    }
}
