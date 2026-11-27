package com.eksad.timesheet.api.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SaveProjectRequest(
        @NotBlank
        @Size(max = 50)
        @Pattern(regexp = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
        String code,
        @NotBlank
        @Size(max = 150)
        String name
) {
}
