package com.eksad.timesheet;

import com.eksad.timesheet.api.error.ApiExceptionHandler;
import com.eksad.timesheet.persistence.entity.UserRole;
import com.eksad.timesheet.persistence.repository.TimesheetRepository;
import com.eksad.timesheet.security.TimesheetUserPrincipal;
import com.eksad.timesheet.service.ReportUnavailableException;
import com.eksad.timesheet.service.TimesheetReportService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TimesheetReportServiceTests {

    @Test
    void databaseFailureIsTranslatedToSafeServiceUnavailableResponse() {
        TimesheetRepository repository = mock(TimesheetRepository.class);
        TimesheetUserPrincipal principal = mock(TimesheetUserPrincipal.class);
        when(principal.getRole()).thenReturn(UserRole.ADMIN);
        when(repository.aggregateReport(anyLong(), any(LocalDate.class), any(LocalDate.class), anyLong()))
                .thenThrow(new DataAccessResourceFailureException("sensitive database detail"));
        TimesheetReportService service = new TimesheetReportService(repository);

        ReportUnavailableException exception = assertThrows(
                ReportUnavailableException.class,
                () -> service.getReport(principal, null, null, null, null)
        );
        var response = new ApiExceptionHandler().reportUnavailable();

        assertEquals("sensitive database detail", exception.getCause().getMessage());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("Rekap tidak tersedia saat ini.", Objects.requireNonNull(response.getBody()).message());
    }
}
