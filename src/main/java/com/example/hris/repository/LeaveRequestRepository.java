package com.example.hris.repository;

import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import java.time.LocalDate;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /**
     * Lists leave requests matching every supplied (non-null) filter, joined with AND.
     * The employee is fetched in the same query to avoid an N+1 pattern when mapping
     * results that read the employee's id and name. A dedicated count query keeps
     * pagination accurate while the fetch join is in place.
     *
     * <p>Date filtering follows the overlap rule: a request is included when its range
     * intersects the search window, i.e. {@code startDate <= toDate} and
     * {@code endDate >= fromDate}.
     */
    @Query(value = """
            select l from LeaveRequest l
            join fetch l.employee e
            where (:employeeId is null or e.id = :employeeId)
              and (:departmentId is null or e.department.id = :departmentId)
              and (:status is null or l.status = :status)
              and (:fromDate is null or l.endDate >= :fromDate)
              and (:toDate is null or l.startDate <= :toDate)
            """,
            countQuery = """
            select count(l) from LeaveRequest l
            where (:employeeId is null or l.employee.id = :employeeId)
              and (:departmentId is null or l.employee.department.id = :departmentId)
              and (:status is null or l.status = :status)
              and (:fromDate is null or l.endDate >= :fromDate)
              and (:toDate is null or l.startDate <= :toDate)
            """)
    Page<LeaveRequest> search(
            @Param("employeeId") Long employeeId,
            @Param("departmentId") Long departmentId,
            @Param("status") LeaveStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    @Query("""
            select count(l) > 0 from LeaveRequest l
            where l.employee.id = :employeeId
              and l.status in :statuses
              and l.startDate <= :endDate
              and l.endDate >= :startDate
            """)
    boolean existsOverlappingRequest(
            @Param("employeeId") Long employeeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<LeaveStatus> statuses);
}
