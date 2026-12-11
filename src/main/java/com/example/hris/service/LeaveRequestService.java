package com.example.hris.service;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSearchFilter;
import com.example.hris.dto.LeaveSubmissionRequest;
import com.example.hris.entity.Employee;
import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.exception.BusinessException;
import com.example.hris.exception.ResourceNotFoundException;
import com.example.hris.repository.EmployeeRepository;
import com.example.hris.repository.LeaveRequestRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveRequestService {

    private static final List<LeaveStatus> BLOCKING_STATUSES = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeRepository employeeRepository;

    public LeaveRequestService(
            LeaveRequestRepository leaveRequestRepository,
            EmployeeRepository employeeRepository) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.employeeRepository = employeeRepository;
    }

    @Transactional
    public LeaveResponse submit(LeaveSubmissionRequest request) {
        validateDates(request.startDate(), request.endDate());

        Employee employee = employeeRepository.findByIdForUpdate(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with id " + request.employeeId()));
        int workingDays = countWorkingDays(request.startDate(), request.endDate());
        if (workingDays == 0) {
            throw new BusinessException("Leave period must include at least one working day", HttpStatus.BAD_REQUEST);
        }
        if (workingDays > employee.getAnnualLeaveBalance()) {
            throw new BusinessException("Insufficient annual leave balance", HttpStatus.CONFLICT);
        }
        if (leaveRequestRepository.existsOverlappingRequest(
                employee.getId(), request.startDate(), request.endDate(), BLOCKING_STATUSES)) {
            throw new BusinessException("Leave dates overlap an existing pending or approved request",
                    HttpStatus.CONFLICT);
        }

        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(request.startDate());
        leave.setEndDate(request.endDate());
        leave.setWorkingDays(workingDays);
        leave.setReason(request.reason().trim());
        return toResponse(leaveRequestRepository.save(leave));
    }

    @Transactional
    public LeaveResponse approve(Long id) {
        LeaveRequest leave = findRequest(id);
        Employee employee = employeeRepository.findByIdForUpdate(leave.getEmployee().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with id " + leave.getEmployee().getId()));
        ensurePending(leave);
        if (employee.getAnnualLeaveBalance() < leave.getWorkingDays()) {
            throw new BusinessException("Insufficient annual leave balance to approve this request",
                    HttpStatus.CONFLICT);
        }

        employee.setAnnualLeaveBalance(employee.getAnnualLeaveBalance() - leave.getWorkingDays());
        leave.setStatus(LeaveStatus.APPROVED);
        leave.setDecidedAt(LocalDateTime.now());
        return toResponse(leave);
    }

    @Transactional
    public LeaveResponse reject(Long id) {
        LeaveRequest leave = findRequest(id);
        ensurePending(leave);
        leave.setStatus(LeaveStatus.REJECTED);
        leave.setDecidedAt(LocalDateTime.now());
        return toResponse(leave);
    }

    /**
     * Lists leave requests matching every supplied filter, newest first by default.
     *
     * <p>Runs inside a read-only transaction because the response needs the employee of each row and
     * {@code spring.jpa.open-in-view} is disabled; the repository join-fetches the employee so the
     * mapping below does not issue one query per row.
     *
     * <p>An employee or department id that matches no request yields an empty page rather than an
     * error: the endpoint reports what exists, it does not assert that the ids exist.
     */
    @Transactional(readOnly = true)
    public Page<LeaveResponse> search(LeaveSearchFilter filter, Pageable pageable) {
        validateSearchPeriod(filter.fromDate(), filter.toDate());
        return leaveRequestRepository.search(
                        filter.employeeId(),
                        filter.departmentId(),
                        filter.status(),
                        filter.fromDate(),
                        filter.toDate(),
                        pageable)
                .map(LeaveRequestService::toResponse);
    }

    private LeaveRequest findRequest(Long id) {
        return leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found with id " + id));
    }

    private void ensurePending(LeaveRequest leave) {
        if (leave.getStatus() != LeaveStatus.PENDING) {
            throw new BusinessException("Only pending requests can be approved or rejected",
                    HttpStatus.CONFLICT);
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate.isBefore(LocalDate.now())) {
            throw new BusinessException("startDate cannot be in the past", HttpStatus.BAD_REQUEST);
        }
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("startDate cannot be after endDate", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateSearchPeriod(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException("fromDate cannot be after toDate", HttpStatus.BAD_REQUEST);
        }
    }

    private int countWorkingDays(LocalDate startDate, LocalDate endDate) {
        int days = 0;
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            DayOfWeek day = date.getDayOfWeek();
            if (day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY) {
                days++;
            }
        }
        return days;
    }

    private static LeaveResponse toResponse(LeaveRequest leave) {
        return new LeaveResponse(
                leave.getId(),
                leave.getEmployee().getId(),
                leave.getEmployee().getFullName(),
                leave.getStartDate(),
                leave.getEndDate(),
                leave.getWorkingDays(),
                leave.getReason(),
                leave.getStatus(),
                leave.getCreatedAt(),
                leave.getDecidedAt());
    }
}
