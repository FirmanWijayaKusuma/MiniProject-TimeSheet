package com.eksad.timesheet.api.auth;

import com.eksad.timesheet.security.TimesheetUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentUserController {

    @GetMapping("/me")
    public CurrentUserResponse currentUser(@AuthenticationPrincipal TimesheetUserPrincipal principal) {
        return AuthController.toResponse(principal);
    }
}
