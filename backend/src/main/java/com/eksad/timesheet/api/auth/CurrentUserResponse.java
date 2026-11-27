package com.eksad.timesheet.api.auth;

import com.eksad.timesheet.persistence.entity.UserRole;

public record CurrentUserResponse(
        Long id,
        String name,
        String email,
        UserRole role
) {
}
