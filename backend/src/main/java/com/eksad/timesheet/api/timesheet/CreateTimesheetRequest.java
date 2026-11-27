package com.eksad.timesheet.api.timesheet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateTimesheetRequest(
        @NotNull Long projectId,
        @NotNull LocalDate workDate,
        @NotBlank @Size(max = 255) String activity,
        @NotNull @Positive Integer durationMinutes,
        String notes
) {
}
