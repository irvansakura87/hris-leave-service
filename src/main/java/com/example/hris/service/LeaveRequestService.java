package com.example.hris.service;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSearchCriteria;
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
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveRequestService {

    private static final List<LeaveStatus> BLOCKING_STATUSES = List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("id", "createdAt", "startDate", "endDate", "status", "decidedAt");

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

    // Search
    @Transactional(readOnly = true)
    public Page<LeaveResponse> search(LeaveSearchCriteria criteria) {
        LocalDate fromDate = criteria.fromDate();
        LocalDate toDate = criteria.toDate();
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException("fromDate must not be after toDate", HttpStatus.BAD_REQUEST);
        }

        Pageable pageable = buildPageable(criteria);
        return leaveRequestRepository.search(
                        criteria.employeeId(),
                        criteria.departmentId(),
                        criteria.status(),
                        fromDate,
                        toDate,
                        pageable)
                .map(LeaveRequestService::toResponse);
    }

    // Pagination
    private Pageable buildPageable(LeaveSearchCriteria criteria) {
        int page = criteria.page() != null ? criteria.page() : 0;
        int size = criteria.size() != null ? criteria.size() : DEFAULT_PAGE_SIZE;
        if (page < 0) {
            throw new BusinessException("page must not be negative", HttpStatus.BAD_REQUEST);
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException("size must be between 1 and " + MAX_PAGE_SIZE, HttpStatus.BAD_REQUEST);
        }
        return PageRequest.of(page, size, parseSort(criteria.sort()));
    }


    //Sorting
    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return DEFAULT_SORT;
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new BusinessException("Unsupported sort field: " + field, HttpStatus.BAD_REQUEST);
        }
        Sort.Direction direction = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;
        return Sort.by(direction, field);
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
