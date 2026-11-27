package com.eksad.timesheet.api.timesheet;

import com.eksad.timesheet.security.TimesheetUserPrincipal;
import com.eksad.timesheet.service.TimesheetService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/timesheets")
public class TimesheetController {

    private final TimesheetService timesheetService;

    public TimesheetController(TimesheetService timesheetService) {
        this.timesheetService = timesheetService;
    }

    @GetMapping
    public PageResponse<TimesheetResponse> listTimesheets(
            @AuthenticationPrincipal TimesheetUserPrincipal principal,
            @RequestParam(name = "date_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(name = "date_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(name = "project_id", required = false) Long projectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return timesheetService.listTimesheets(principal, dateFrom, dateTo, projectId, page, size);
    }

    @GetMapping("/{id}")
    public TimesheetResponse getTimesheet(
            @PathVariable Long id,
            @AuthenticationPrincipal TimesheetUserPrincipal principal
    ) {
        return timesheetService.getTimesheet(id, principal);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TimesheetResponse createTimesheet(
            @Valid @RequestBody CreateTimesheetRequest request,
            @AuthenticationPrincipal TimesheetUserPrincipal principal
    ) {
        return timesheetService.createTimesheet(request, principal);
    }

    @PutMapping("/{id}")
    public TimesheetResponse updateTimesheet(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTimesheetRequest request,
            @AuthenticationPrincipal TimesheetUserPrincipal principal
    ) {
        return timesheetService.updateTimesheet(id, request, principal);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTimesheet(
            @PathVariable Long id,
            @AuthenticationPrincipal TimesheetUserPrincipal principal
    ) {
        timesheetService.deleteTimesheet(id, principal);
    }
}
