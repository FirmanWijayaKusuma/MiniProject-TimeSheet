package com.eksad.timesheet.api.timesheet;

import com.eksad.timesheet.persistence.entity.TimesheetEntity;

import java.time.Instant;
import java.time.LocalDate;

public record TimesheetResponse(
        Long id,
        Long userId,
        String userName,
        Long projectId,
        String projectCode,
        String projectName,
        LocalDate workDate,
        String activity,
        Integer durationMinutes,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {

    public static TimesheetResponse from(TimesheetEntity timesheet) {
        return new TimesheetResponse(
                timesheet.getId(),
                timesheet.getUser().getId(),
                timesheet.getUser().getName(),
                timesheet.getProject().getId(),
                timesheet.getProject().getCode(),
                timesheet.getProject().getName(),
                timesheet.getWorkDate(),
                timesheet.getActivity(),
                timesheet.getDurationMinutes(),
                timesheet.getNotes(),
                timesheet.getCreatedAt(),
                timesheet.getUpdatedAt()
        );
    }
}
