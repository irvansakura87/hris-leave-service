package com.example.hris.controller;

import com.example.hris.controller.support.LeavePageRequestFactory;
import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSearchFilter;
import com.example.hris.dto.LeaveSubmissionRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.service.LeaveRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leaves")
public class LeaveRequestController {

    private final LeaveRequestService leaveRequestService;

    public LeaveRequestController(LeaveRequestService leaveRequestService) {
        this.leaveRequestService = leaveRequestService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveResponse submit(@Valid @RequestBody LeaveSubmissionRequest request) {
        return leaveRequestService.submit(request);
    }

    @GetMapping
    @Operation(
            summary = "List leave requests",
            description = """
                    Returns a page of leave requests for HR staff and managers to review. Every filter is
                    optional and all supplied filters are combined with logical AND; no match yields an
                    empty page. When fromDate or toDate is supplied, a request is included when its own
                    period overlaps the search period (leave.startDate <= toDate and leave.endDate >= \
                    fromDate), boundary dates included.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of matching leave requests, possibly empty"),
            @ApiResponse(responseCode = "400",
                    description = "A reversed date range, an unsupported status or sort field, "
                            + "a negative page index, or a page size outside 1-100")
    })
    public Page<LeaveResponse> search(
            @Parameter(description = "Restrict results to requests submitted by this employee", example = "1")
            @RequestParam(required = false) Long employeeId,

            @Parameter(description = "Restrict results to employees in this department", example = "1")
            @RequestParam(required = false) Long departmentId,

            @Parameter(description = "Filter by leave request status")
            @RequestParam(required = false) LeaveStatus status,

            @Parameter(description = "Start of the search period (yyyy-MM-dd); must not be after toDate",
                    example = "2027-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,

            @Parameter(description = "End of the search period (yyyy-MM-dd); must not be before fromDate",
                    example = "2027-01-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,

            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(required = false) Integer page,

            @Parameter(description = "Page size; defaults to 20, maximum 100", example = "20")
            @RequestParam(required = false) Integer size,

            @Parameter(description = "Sort expression as field or field,direction. Repeatable. Defaults to "
                    + "createdAt,desc. Sortable fields: id, createdAt, decidedAt, startDate, endDate, status, "
                    + "workingDays",
                    example = "createdAt,desc")
            @RequestParam(required = false) List<String> sort) {

        LeaveSearchFilter filter = new LeaveSearchFilter(employeeId, departmentId, status, fromDate, toDate);
        return leaveRequestService.search(filter, LeavePageRequestFactory.create(page, size, sort));
    }

    @PatchMapping("/{id}/approve")
    public LeaveResponse approve(@PathVariable Long id) {
        return leaveRequestService.approve(id);
    }

    @PatchMapping("/{id}/reject")
    public LeaveResponse reject(@PathVariable Long id) {
        return leaveRequestService.reject(id);
    }
}
