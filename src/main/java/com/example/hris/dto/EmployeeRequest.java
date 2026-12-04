package com.example.hris.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmployeeRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 100) String position,
        @NotBlank @Size(max = 100) String departmentName,
        Long managerId,
        @Min(0) Integer annualLeaveBalance) {
}
