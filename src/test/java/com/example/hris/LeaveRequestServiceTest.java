package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSubmissionRequest;
import com.example.hris.entity.Employee;
import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.exception.BusinessException;
import com.example.hris.repository.EmployeeRepository;
import com.example.hris.repository.LeaveRequestRepository;
import com.example.hris.service.LeaveRequestService;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

class LeaveRequestServiceTest {

    @Mock
    private LeaveRequestRepository leaveRequestRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    private LeaveRequestService service;
    private Employee employee;
    private LeaveRequest savedLeave;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new LeaveRequestService(leaveRequestRepository, employeeRepository);
        employee = new Employee();
        employee.setId(7L);
        employee.setFullName("Test Employee");
        employee.setAnnualLeaveBalance(12);
        when(employeeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(employee));
        when(leaveRequestRepository.existsOverlappingRequest(anyLong(), any(), any(), anyCollection()))
                .thenReturn(false);
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(invocation -> {
            LeaveRequest request = invocation.getArgument(0);
            request.setId(1L);
            savedLeave = request;
            return request;
        });
        when(leaveRequestRepository.findById(1L)).thenAnswer(invocation -> Optional.ofNullable(savedLeave));
    }

    @Test
    void submitsRequestCountingWeekdaysAndDeductsBalanceOnlyWhenApproved() {
        LocalDate monday = nextWeekday();
        LeaveResponse submitted = service.submit(
                new LeaveSubmissionRequest(7L, monday, monday.plusDays(6), "Vacation"));

        assertThat(submitted.workingDays()).isEqualTo(5);
        assertThat(submitted.status()).isEqualTo(LeaveStatus.PENDING);
        assertThat(employee.getAnnualLeaveBalance()).isEqualTo(12);

        LeaveResponse approved = service.approve(submitted.id());

        assertThat(approved.status()).isEqualTo(LeaveStatus.APPROVED);
        assertThat(employee.getAnnualLeaveBalance()).isEqualTo(7);
    }

    @Test
    void rejectsPastDatesAndOverlappingRequests() {
        assertThatThrownBy(() -> service.submit(new LeaveSubmissionRequest(
                7L, LocalDate.now().minusDays(1), LocalDate.now(), "Past")))
                .isInstanceOf(BusinessException.class);

        LocalDate futureDate = LocalDate.now().plusDays(10);
        when(leaveRequestRepository.existsOverlappingRequest(
                eq(7L), eq(futureDate), eq(futureDate), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> service.submit(
                new LeaveSubmissionRequest(7L, futureDate, futureDate, "Overlap")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void approvalDoesNotAllowBalanceToBecomeNegative() {
        LocalDate futureDate = nextWeekday();
        LeaveRequest leave = new LeaveRequest();
        leave.setId(9L);
        leave.setEmployee(employee);
        leave.setStartDate(futureDate);
        leave.setEndDate(futureDate);
        leave.setWorkingDays(3);
        leave.setStatus(LeaveStatus.PENDING);
        when(leaveRequestRepository.findById(9L)).thenReturn(Optional.of(leave));
        employee.setAnnualLeaveBalance(2);

        assertThatThrownBy(() -> service.approve(9L))
                .isInstanceOf(BusinessException.class);
        assertThat(employee.getAnnualLeaveBalance()).isEqualTo(2);
    }

    private LocalDate nextWeekday() {
        LocalDate date = LocalDate.now().plusDays(1);
        while (date.getDayOfWeek().getValue() > 5) {
            date = date.plusDays(1);
        }
        return date;
    }
}
