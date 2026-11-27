package com.eksad.timesheet.persistence.repository;

public interface TimesheetReportProjection {

    Long getUserId();

    String getUserName();

    Long getProjectId();

    String getProjectCode();

    String getProjectName();

    Long getEntryCount();

    Long getTotalDurationMinutes();
}
