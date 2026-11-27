package com.eksad.timesheet.api.user;

import com.eksad.timesheet.persistence.entity.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Pattern(regexp = ".*\\S.*") @Size(min = 1, max = 150) String name,
        @Pattern(regexp = ".*\\S.*") @Email @Size(max = 255) String email,
        @Pattern(regexp = ".*\\S.*") @Size(min = 8, max = 72) String password,
        UserRole role,
        Boolean active
) {
}
