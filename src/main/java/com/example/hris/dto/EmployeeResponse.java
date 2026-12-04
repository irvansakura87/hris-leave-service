package com.example.hris.dto;

public record EmployeeResponse(
        Long id,
        String fullName,
        String email,
        String position,
        String departmentName,
        Long managerId,
        int annualLeaveBalance) {
}
