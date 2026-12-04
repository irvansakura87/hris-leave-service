package com.example.hris.controller;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSubmissionRequest;
import com.example.hris.service.LeaveRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

    @PatchMapping("/{id}/approve")
    public LeaveResponse approve(@PathVariable Long id) {
        return leaveRequestService.approve(id);
    }

    @PatchMapping("/{id}/reject")
    public LeaveResponse reject(@PathVariable Long id) {
        return leaveRequestService.reject(id);
    }
}
