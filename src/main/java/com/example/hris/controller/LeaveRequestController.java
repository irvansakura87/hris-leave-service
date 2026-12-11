package com.example.hris.controller;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSearchCriteria;
import com.example.hris.dto.LeaveSubmissionRequest;
import com.example.hris.exception.ApiError;
import com.example.hris.service.LeaveRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
                    Returns a paginated list of leave requests for HR staff and managers. \
                    All filters are optional and combined with logical AND. When date filters are supplied, \
                    requests whose range overlaps the search window are included \
                    (leave.startDate <= toDate and leave.endDate >= fromDate). \
                    If both dates are given, fromDate must not be later than toDate. \
                    Page size defaults to 20 and may not exceed 100.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Matching leave requests; an empty page when none match"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid filter or pagination input "
                            + "(reversed date range, unsupported status, negative page, or size outside 1-100)",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public Page<LeaveResponse> list(@Valid @ParameterObject LeaveSearchCriteria criteria) {
        return leaveRequestService.search(criteria);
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
