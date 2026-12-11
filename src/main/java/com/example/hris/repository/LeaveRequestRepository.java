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
            join l.employee e
            where (:employeeId is null or e.id = :employeeId)
              and (:departmentId is null or e.department.id = :departmentId)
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
}
