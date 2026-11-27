package com.eksad.timesheet.api.error;

import com.eksad.timesheet.service.DuplicateEmailException;
import com.eksad.timesheet.service.DuplicateProjectCodeException;
import com.eksad.timesheet.service.ForbiddenAccessException;
import com.eksad.timesheet.service.InvalidRequestException;
import com.eksad.timesheet.service.ProjectNotFoundException;
import com.eksad.timesheet.service.ReportUnavailableException;
import com.eksad.timesheet.service.TimesheetNotFoundException;
import com.eksad.timesheet.service.UserNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiErrorResponse> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("Input tidak valid."));
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiErrorResponse> duplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("Email sudah digunakan."));
    }

    @ExceptionHandler(DuplicateProjectCodeException.class)
    public ResponseEntity<ApiErrorResponse> duplicateProjectCode() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("Kode project sudah digunakan."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> dataConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("Data bertentangan dengan resource yang sudah ada."));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> userNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiErrorResponse("Pengguna tidak ditemukan."));
    }

    @ExceptionHandler({TimesheetNotFoundException.class, ProjectNotFoundException.class})
    public ResponseEntity<ApiErrorResponse> resourceNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiErrorResponse("Resource tidak ditemukan."));
    }

    @ExceptionHandler(ForbiddenAccessException.class)
    public ResponseEntity<ApiErrorResponse> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiErrorResponse("Akses ditolak."));
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiErrorResponse> invalidFilter(InvalidRequestException exception) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse(exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> invalidParameter() {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("Parameter request tidak valid."));
    }

    @ExceptionHandler(ReportUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> reportUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiErrorResponse("Rekap tidak tersedia saat ini."));
    }
}
