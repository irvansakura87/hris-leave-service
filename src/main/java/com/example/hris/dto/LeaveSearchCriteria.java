package com.example.hris.dto;

import com.example.hris.entity.LeaveStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;

/**
 * Optional, combinable filters for the leave request listing endpoint
 * ({@code GET /api/leaves}). All fields are nullable: a {@code null} value means
 * the corresponding filter is not applied. Pagination defaults (page 0, size 20)
 * are resolved by the service; only the range constraints are enforced here so
 * that invalid input is rejected with HTTP 400 via the standard error handler.
 */
public record LeaveSearchCriteria(
        @Schema(description = "Restrict results to requests submitted by this employee.", example = "1")
        Long employeeId,

        @Schema(description = "Restrict results to employees in this department.", example = "1")
        Long departmentId,

        @Schema(description = "Filter by leave request status.")
        LeaveStatus status,

        @Schema(description = "Start of the search period (inclusive), yyyy-MM-dd.", example = "2027-01-01")
        LocalDate fromDate,

        @Schema(description = "End of the search period (inclusive), yyyy-MM-dd.", example = "2027-01-31")
        LocalDate toDate,

        @Schema(description = "Zero-based page index.", example = "0", defaultValue = "0")
        @Min(value = 0, message = "page must not be negative") Integer page,

        @Schema(description = "Page size; default 20, maximum 100.", example = "20", defaultValue = "20")
        @Min(value = 1, message = "size must be at least 1")
        @Max(value = 100, message = "size must not exceed 100") Integer size,

        @Schema(
                description = "Sort field and direction, e.g. createdAt,desc. "
                        + "Allowed fields: id, createdAt, startDate, endDate, status, decidedAt.",
                example = "createdAt,desc",
                defaultValue = "createdAt,desc")
        String sort) {
}
