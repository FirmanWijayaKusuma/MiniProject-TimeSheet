package com.eksad.timesheet.service;

import com.eksad.timesheet.api.report.TimesheetReportItem;
import com.eksad.timesheet.api.report.TimesheetReportResponse;
import com.eksad.timesheet.persistence.entity.UserRole;
import com.eksad.timesheet.persistence.repository.TimesheetRepository;
import com.eksad.timesheet.security.TimesheetUserPrincipal;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class TimesheetReportService {

    private static final long NO_ID_FILTER = 0L;
    private static final LocalDate EARLIEST_DATE = LocalDate.of(1, 1, 1);
    private static final LocalDate LATEST_DATE = LocalDate.of(9999, 12, 31);

    private final TimesheetRepository timesheetRepository;

    public TimesheetReportService(TimesheetRepository timesheetRepository) {
        this.timesheetRepository = timesheetRepository;
    }

    @Transactional(readOnly = true)
    public TimesheetReportResponse getReport(
            TimesheetUserPrincipal principal,
            LocalDate dateFrom,
            LocalDate dateTo,
            Long projectId,
            Long requestedUserId
    ) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new InvalidRequestException("date_from harus sebelum atau sama dengan date_to.");
        }

        boolean admin = principal.getRole() == UserRole.ADMIN;
        Long filterUserId = admin
                ? (requestedUserId == null ? NO_ID_FILTER : requestedUserId)
                : principal.getId();
        LocalDate effectiveDateFrom = dateFrom == null ? EARLIEST_DATE : dateFrom;
        LocalDate effectiveDateTo = dateTo == null ? LATEST_DATE : dateTo;
        Long effectiveProjectId = projectId == null ? NO_ID_FILTER : projectId;
        try {
            var items = timesheetRepository.aggregateReport(
                            filterUserId,
                            effectiveDateFrom,
                            effectiveDateTo,
                            effectiveProjectId
                    )
                    .stream()
                    .map(TimesheetReportItem::from)
                    .toList();
            return TimesheetReportResponse.from(items);
        } catch (DataAccessException exception) {
            throw new ReportUnavailableException(exception);
        }
    }
}
