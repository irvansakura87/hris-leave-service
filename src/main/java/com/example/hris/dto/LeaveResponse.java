package com.example.hris.dto;

import com.example.hris.entity.LeaveStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record LeaveResponse(
        Long id,
        Long employeeId,
        String employeeName,
        LocalDate startDate,
        LocalDate endDate,
        int workingDays,
        String reason,
        LeaveStatus status,
        LocalDateTime createdAt,
        LocalDateTime decidedAt) {
}
