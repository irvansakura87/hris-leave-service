package com.example.hris.dto;

import com.example.hris.entity.LeaveStatus;
import java.time.LocalDate;

/**
 * Optional filters for the leave request listing. Every field is nullable; a null field means the
 * filter is not applied. Supplied filters are combined with logical AND.
 *
 * @param employeeId   restrict results to requests submitted by this employee
 * @param departmentId restrict results to employees in this department
 * @param status       restrict results to this leave request status
 * @param fromDate     start of the search period; a request is included when its own period overlaps
 * @param toDate       end of the search period; a request is included when its own period overlaps
 */
public record LeaveSearchFilter(
        Long employeeId,
        Long departmentId,
        LeaveStatus status,
        LocalDate fromDate,
        LocalDate toDate) {
}
