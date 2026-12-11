package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.hris.dto.LeaveResponse;
import com.example.hris.dto.LeaveSearchCriteria;
import com.example.hris.entity.Department;
import com.example.hris.entity.Employee;
import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.exception.BusinessException;
import com.example.hris.repository.DepartmentRepository;
import com.example.hris.repository.EmployeeRepository;
import com.example.hris.repository.LeaveRequestRepository;
import com.example.hris.service.LeaveRequestService;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration test for the leave request listing logic in the service and repository
 * layers (steps 2 and 3). Runs against the default in-memory H2 database and exercises
 * the real JPQL query, so it covers filtering, the date-overlap rule, pagination,
 * sorting, empty results, and invalid input.
 */
@SpringBootTest
@Transactional
class LeaveRequestSearchTest {

    @Autowired
    private LeaveRequestService service;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    private Long financeId;
    private Long ayuId;
    private Long citraId;

    private Long l1Id; // Ayu   PENDING  2027-01-11..01-15 (Finance)
    private Long l2Id; // Ayu   APPROVED 2027-02-01..02-05 (Finance)
    private Long l3Id; // Bima  PENDING  2027-01-20..01-22 (Finance)
    private Long l4Id; // Citra REJECTED 2027-01-05..01-07 (Engineering)

    @BeforeEach
    void setUp() {
        leaveRequestRepository.deleteAll();
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();

        Department finance = departmentRepository.save(new Department("Finance"));
        Department engineering = departmentRepository.save(new Department("Engineering"));
        financeId = finance.getId();

        Employee ayu = employeeRepository.save(employee("Ayu Putri", "ayu@example.com", finance));
        Employee bima = employeeRepository.save(employee("Bima Sakti", "bima@example.com", finance));
        Employee citra = employeeRepository.save(employee("Citra Dewi", "citra@example.com", engineering));
        ayuId = ayu.getId();
        citraId = citra.getId();

        l1Id = save(ayu, LocalDate.of(2027, 1, 11), LocalDate.of(2027, 1, 15), LeaveStatus.PENDING);
        l2Id = save(ayu, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 5), LeaveStatus.APPROVED);
        l3Id = save(bima, LocalDate.of(2027, 1, 20), LocalDate.of(2027, 1, 22), LeaveStatus.PENDING);
        l4Id = save(citra, LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 7), LeaveStatus.REJECTED);
    }

    // 1. Listing without filters, including pagination.

    @Test
    void listsAllWithoutFilters() {
        Page<LeaveResponse> page = service.search(criteria(null, null, null, null, null, null, null, null));
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getContent()).hasSize(4);
        assertThat(page.getSize()).isEqualTo(20);
    }

    @Test
    void paginatesResults() {
        Page<LeaveResponse> first = service.search(criteria(null, null, null, null, null, 0, 2, "startDate,asc"));
        assertThat(first.getTotalElements()).isEqualTo(4);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(first.getContent()).hasSize(2);

        Page<LeaveResponse> second = service.search(criteria(null, null, null, null, null, 1, 2, "startDate,asc"));
        assertThat(second.getContent()).hasSize(2);
        assertThat(second.getNumber()).isEqualTo(1);
    }

    // 2. Filtering by employee, department, and status.

    @Test
    void filtersByEmployee() {
        Page<LeaveResponse> page = service.search(criteria(ayuId, null, null, null, null, null, null, null));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactlyInAnyOrder(l1Id, l2Id);
        assertThat(page.getContent()).allSatisfy(r -> {
            assertThat(r.employeeId()).isEqualTo(ayuId);
            assertThat(r.employeeName()).isEqualTo("Ayu Putri");
        });
    }

    @Test
    void filtersByDepartment() {
        Page<LeaveResponse> page = service.search(criteria(null, financeId, null, null, null, null, null, null));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactlyInAnyOrder(l1Id, l2Id, l3Id);
    }

    @Test
    void filtersByStatus() {
        Page<LeaveResponse> page = service.search(criteria(null, null, LeaveStatus.PENDING, null, null, null, null, null));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactlyInAnyOrder(l1Id, l3Id);
    }

    // 3. Combining multiple filters in one request.

    @Test
    void combinesFiltersWithAnd() {
        Page<LeaveResponse> page =
                service.search(criteria(ayuId, financeId, LeaveStatus.APPROVED, null, null, null, null, null));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactly(l2Id);
    }

    // 4. Date-range overlap behavior, including boundary dates.

    @Test
    void appliesDateOverlapRule() {
        Page<LeaveResponse> jan = service.search(
                criteria(null, null, null, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), null, null, null));
        assertThat(jan.getContent()).extracting(LeaveResponse::id).containsExactlyInAnyOrder(l1Id, l3Id, l4Id);
    }

    @Test
    void includesLeaveTouchingBoundaryDate() {
        // Single-day window equal to L1's endDate (2027-01-15): overlap rule must include it.
        Page<LeaveResponse> page = service.search(
                criteria(null, null, null, LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 15), null, null, null));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactly(l1Id);
    }

    @Test
    void appliesSingleSidedFromDate() {
        Page<LeaveResponse> page =
                service.search(criteria(null, null, null, LocalDate.of(2027, 1, 20), null, null, null, null));
        // endDate >= 2027-01-20 -> L3 (..01-22) and L2 (Feb); excludes L1 (..01-15) and L4 (..01-07).
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactlyInAnyOrder(l3Id, l2Id);
    }

    // 5. Empty results and invalid date ranges.

    @Test
    void returnsEmptyPageForValidFilterWithNoMatches() {
        Page<LeaveResponse> page =
                service.search(criteria(citraId, null, LeaveStatus.PENDING, null, null, null, null, null));
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getContent()).isEmpty();
    }

    @Test
    void rejectsReversedDateRange() {
        assertThatThrownBy(() -> service.search(
                criteria(null, null, null, LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 1), null, null, null)))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    // 6. Invalid pagination values and the maximum page-size constraint.

    @Test
    void rejectsNegativePage() {
        assertThatThrownBy(() -> service.search(criteria(null, null, null, null, null, -1, 20, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsSizeAboveMaximum() {
        assertThatThrownBy(() -> service.search(criteria(null, null, null, null, null, 0, 101, null)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void allowsMaximumSize() {
        Page<LeaveResponse> page = service.search(criteria(null, null, null, null, null, 0, 100, null));
        assertThat(page.getSize()).isEqualTo(100);
        assertThat(page.getTotalElements()).isEqualTo(4);
    }

    @Test
    void sortsByStartDateAscending() {
        Page<LeaveResponse> page = service.search(criteria(null, null, null, null, null, null, null, "startDate,asc"));
        assertThat(page.getContent()).extracting(LeaveResponse::id).containsExactly(l4Id, l1Id, l3Id, l2Id);
    }

    @Test
    void rejectsUnsupportedSortField() {
        assertThatThrownBy(() ->
                service.search(criteria(null, null, null, null, null, null, null, "employeeName,asc")))
                .isInstanceOf(BusinessException.class);
    }

    private Employee employee(String fullName, String email, Department department) {
        Employee employee = new Employee();
        employee.setFullName(fullName);
        employee.setEmail(email);
        employee.setPosition("Staff");
        employee.setAnnualLeaveBalance(12);
        employee.setDepartment(department);
        return employee;
    }

    private Long save(Employee employee, LocalDate start, LocalDate end, LeaveStatus status) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(start);
        leave.setEndDate(end);
        leave.setWorkingDays(1);
        leave.setReason("test");
        leave.setStatus(status);
        return leaveRequestRepository.save(leave).getId();
    }

    private LeaveSearchCriteria criteria(
            Long employeeId,
            Long departmentId,
            LeaveStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            Integer page,
            Integer size,
            String sort) {
        return new LeaveSearchCriteria(employeeId, departmentId, status, fromDate, toDate, page, size, sort);
    }
}
