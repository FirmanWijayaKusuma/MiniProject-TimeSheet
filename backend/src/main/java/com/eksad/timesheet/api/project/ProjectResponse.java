package com.eksad.timesheet.api.project;

import com.eksad.timesheet.persistence.entity.ProjectEntity;

public record ProjectResponse(
        Long id,
        String code,
        String name
) {

    public static ProjectResponse from(ProjectEntity project) {
        return new ProjectResponse(project.getId(), project.getCode(), project.getName());
    }
}
