package com.eksad.timesheet.api.report;

import com.eksad.timesheet.security.TimesheetUserPrincipal;
import com.eksad.timesheet.service.TimesheetReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/reports/timesheets")
public class TimesheetReportController {

    private final TimesheetReportService timesheetReportService;

    public TimesheetReportController(TimesheetReportService timesheetReportService) {
        this.timesheetReportService = timesheetReportService;
    }

    @GetMapping
    public TimesheetReportResponse getTimesheetReport(
            @AuthenticationPrincipal TimesheetUserPrincipal principal,
            @RequestParam(name = "date_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(name = "date_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(name = "project_id", required = false) Long projectId,
            @RequestParam(name = "user_id", required = false) Long userId
    ) {
        return timesheetReportService.getReport(principal, dateFrom, dateTo, projectId, userId);
    }
}
