package com.eksad.timesheet.service;

import com.eksad.timesheet.api.timesheet.CreateTimesheetRequest;
import com.eksad.timesheet.api.timesheet.PageResponse;
import com.eksad.timesheet.api.timesheet.TimesheetResponse;
import com.eksad.timesheet.api.timesheet.UpdateTimesheetRequest;
import com.eksad.timesheet.persistence.entity.ProjectEntity;
import com.eksad.timesheet.persistence.entity.TimesheetEntity;
import com.eksad.timesheet.persistence.entity.UserEntity;
import com.eksad.timesheet.persistence.entity.UserRole;
import com.eksad.timesheet.persistence.repository.ProjectRepository;
import com.eksad.timesheet.persistence.repository.TimesheetRepository;
import com.eksad.timesheet.persistence.repository.UserRepository;
import com.eksad.timesheet.security.TimesheetUserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class TimesheetService {

    private final TimesheetRepository timesheetRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    public TimesheetService(
            TimesheetRepository timesheetRepository,
            UserRepository userRepository,
            ProjectRepository projectRepository
    ) {
        this.timesheetRepository = timesheetRepository;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<TimesheetResponse> listTimesheets(
            TimesheetUserPrincipal principal,
            LocalDate dateFrom,
            LocalDate dateTo,
            Long projectId,
            int page,
            int size
    ) {
        validateFilters(dateFrom, dateTo, page, size);

        Specification<TimesheetEntity> specification = (root, query, builder) -> {
            var predicates = builder.conjunction();
            if (principal.getRole() != UserRole.ADMIN) {
                predicates = builder.and(predicates, builder.equal(root.get("user").get("id"), principal.getId()));
            }
            if (dateFrom != null) {
                predicates = builder.and(predicates, builder.greaterThanOrEqualTo(root.get("workDate"), dateFrom));
            }
            if (dateTo != null) {
                predicates = builder.and(predicates, builder.lessThanOrEqualTo(root.get("workDate"), dateTo));
            }
            if (projectId != null) {
                predicates = builder.and(predicates, builder.equal(root.get("project").get("id"), projectId));
            }
            return predicates;
        };
        Page<TimesheetEntity> timesheets = timesheetRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(
                        Sort.Order.desc("workDate"),
                        Sort.Order.desc("id")
                ))
        );
        return PageResponse.from(timesheets.map(TimesheetResponse::from));
    }

    @Transactional(readOnly = true)
    public TimesheetResponse getTimesheet(Long id, TimesheetUserPrincipal principal) {
        TimesheetEntity timesheet = findTimesheet(id);
        if (principal.getRole() != UserRole.ADMIN && !owns(timesheet, principal)) {
            throw new ForbiddenAccessException();
        }
        return TimesheetResponse.from(timesheet);
    }

    @Transactional
    public TimesheetResponse createTimesheet(
            CreateTimesheetRequest request,
            TimesheetUserPrincipal principal
    ) {
        UserEntity owner = userRepository.findById(principal.getId())
                .filter(UserEntity::isActive)
                .orElseThrow(UserNotFoundException::new);
        ProjectEntity project = findActiveProject(request.projectId());
        TimesheetEntity timesheet = TimesheetEntity.create(
                owner,
                project,
                request.workDate(),
                request.activity().trim(),
                request.durationMinutes(),
                request.notes()
        );
        return TimesheetResponse.from(timesheetRepository.saveAndFlush(timesheet));
    }

    @Transactional
    public TimesheetResponse updateTimesheet(
            Long id,
            UpdateTimesheetRequest request,
            TimesheetUserPrincipal principal
    ) {
        TimesheetEntity timesheet = findTimesheet(id);
        requireOwner(timesheet, principal);
        ProjectEntity project = findActiveProject(request.projectId());
        timesheet.changeProject(project);
        timesheet.update(
                request.workDate(),
                request.activity().trim(),
                request.durationMinutes(),
                request.notes()
        );
        return TimesheetResponse.from(timesheetRepository.saveAndFlush(timesheet));
    }

    @Transactional
    public void deleteTimesheet(Long id, TimesheetUserPrincipal principal) {
        TimesheetEntity timesheet = findTimesheet(id);
        requireOwner(timesheet, principal);
        timesheetRepository.delete(timesheet);
    }

    private void validateFilters(LocalDate dateFrom, LocalDate dateTo, int page, int size) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new InvalidRequestException("date_from harus sebelum atau sama dengan date_to.");
        }
        if (page < 0) {
            throw new InvalidRequestException("page tidak boleh negatif.");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("size harus antara 1 dan 100.");
        }
    }

    private TimesheetEntity findTimesheet(Long id) {
        return timesheetRepository.findById(id)
                .orElseThrow(TimesheetNotFoundException::new);
    }

    private ProjectEntity findActiveProject(Long projectId) {
        return projectRepository.findByIdAndActiveTrue(projectId)
                .orElseThrow(ProjectNotFoundException::new);
    }

    private void requireOwner(TimesheetEntity timesheet, TimesheetUserPrincipal principal) {
        if (!owns(timesheet, principal)) {
            throw new ForbiddenAccessException();
        }
    }

    private boolean owns(TimesheetEntity timesheet, TimesheetUserPrincipal principal) {
        return timesheet.getUser().getId().equals(principal.getId());
    }
}
