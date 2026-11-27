package com.eksad.timesheet.persistence.repository;

import com.eksad.timesheet.persistence.entity.TimesheetEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TimesheetRepository extends
        JpaRepository<TimesheetEntity, Long>,
        JpaSpecificationExecutor<TimesheetEntity> {

    @Query("""
            SELECT t.user.id AS userId,
                   t.user.name AS userName,
                   t.project.id AS projectId,
                   t.project.code AS projectCode,
                   t.project.name AS projectName,
                   COUNT(t.id) AS entryCount,
                   SUM(t.durationMinutes) AS totalDurationMinutes
            FROM TimesheetEntity t
            WHERE (:filterUserId = 0 OR t.user.id = :filterUserId)
              AND t.workDate >= :dateFrom
              AND t.workDate <= :dateTo
              AND (:projectId = 0 OR t.project.id = :projectId)
            GROUP BY t.user.id, t.user.name, t.project.id, t.project.code, t.project.name
            ORDER BY t.user.name, t.project.name
            """)
    List<TimesheetReportProjection> aggregateReport(
            @Param("filterUserId") Long filterUserId,
            @Param("dateFrom") LocalDate dateFrom,
            @Param("dateTo") LocalDate dateTo,
            @Param("projectId") Long projectId
    );
}
