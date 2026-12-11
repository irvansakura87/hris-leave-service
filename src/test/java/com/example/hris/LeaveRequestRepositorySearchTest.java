package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.hris.entity.Department;
import com.example.hris.entity.Employee;
import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.repository.DepartmentRepository;
import com.example.hris.repository.EmployeeRepository;
import com.example.hris.repository.LeaveRequestRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * Validates the dynamic filter query at the SQL level: the optional filters, the date overlap rule
 * including boundary dates, and sorting.
 */
@DataJpaTest
class LeaveRequestRepositorySearchTest {

    private static final LocalDate FROM = LocalDate.parse("2027-01-10");
    private static final LocalDate TO = LocalDate.parse("2027-01-20");

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    private Employee ayu;
    private Employee budi;
    private Employee citra;
    private Department engineering;
    private Department finance;

    @BeforeEach
    void seed() {
        engineering = departmentRepository.save(new Department("Engineering"));
        finance = departmentRepository.save(new Department("Finance"));
        ayu = saveEmployee("Ayu Putri", "ayu@example.com", engineering);
        budi = saveEmployee("Budi Santoso", "budi@example.com", engineering);
        citra = saveEmployee("Citra Dewi", "citra@example.com", finance);
    }

    @Test
    void returnsEveryRequestWhenNoFilterIsSupplied() {
        saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);
        saveLeave(budi, "2027-03-01", "2027-03-05", LeaveStatus.APPROVED);
        saveLeave(citra, "2027-05-04", "2027-05-06", LeaveStatus.REJECTED);

        assertThat(search(null, null, null, null, null)).hasSize(3);
    }

    @Test
    void filtersByEmployeeDepartmentAndStatusIndependently() {
        LeaveRequest ayuPending = saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);
        LeaveRequest budiApproved = saveLeave(budi, "2027-03-01", "2027-03-05", LeaveStatus.APPROVED);
        LeaveRequest citraPending = saveLeave(citra, "2027-05-04", "2027-05-06", LeaveStatus.PENDING);

        assertThat(search(ayu.getId(), null, null, null, null))
                .extracting(LeaveRequest::getId).containsExactly(ayuPending.getId());
        assertThat(search(null, engineering.getId(), null, null, null))
                .extracting(LeaveRequest::getId)
                .containsExactlyInAnyOrder(ayuPending.getId(), budiApproved.getId());
        assertThat(search(null, null, LeaveStatus.PENDING, null, null))
                .extracting(LeaveRequest::getId)
                .containsExactlyInAnyOrder(ayuPending.getId(), citraPending.getId());
        assertThat(search(null, null, LeaveStatus.APPROVED, null, null))
                .extracting(LeaveRequest::getId).containsExactly(budiApproved.getId());
    }

    @Test
    void combinesFiltersWithLogicalAnd() {
        saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);
        LeaveRequest match = saveLeave(budi, "2027-01-12", "2027-01-14", LeaveStatus.APPROVED);
        saveLeave(budi, "2027-06-01", "2027-06-02", LeaveStatus.APPROVED);
        saveLeave(citra, "2027-01-12", "2027-01-14", LeaveStatus.APPROVED);

        assertThat(search(budi.getId(), engineering.getId(), LeaveStatus.APPROVED, FROM, TO))
                .extracting(LeaveRequest::getId).containsExactly(match.getId());
    }

    @Test
    void includesRequestsWhoseBoundaryDateTouchesTheSearchPeriod() {
        LeaveRequest endsOnFromDate = saveLeave(ayu, "2027-01-05", "2027-01-10", LeaveStatus.PENDING);
        LeaveRequest startsOnToDate = saveLeave(ayu, "2027-01-20", "2027-01-25", LeaveStatus.PENDING);
        LeaveRequest enclosesPeriod = saveLeave(budi, "2027-01-01", "2027-01-31", LeaveStatus.PENDING);
        LeaveRequest insidePeriod = saveLeave(citra, "2027-01-12", "2027-01-14", LeaveStatus.PENDING);
        LeaveRequest endsOneDayBefore = saveLeave(ayu, "2027-01-01", "2027-01-09", LeaveStatus.PENDING);
        LeaveRequest startsOneDayAfter = saveLeave(ayu, "2027-01-21", "2027-01-29", LeaveStatus.PENDING);

        assertThat(search(null, null, null, FROM, TO))
                .extracting(LeaveRequest::getId)
                .containsExactlyInAnyOrder(
                        endsOnFromDate.getId(),
                        startsOnToDate.getId(),
                        enclosesPeriod.getId(),
                        insidePeriod.getId())
                .doesNotContain(endsOneDayBefore.getId(), startsOneDayAfter.getId());
    }

    @Test
    void appliesEachDateBoundOnItsOwnWhenOnlyOneIsSupplied() {
        LeaveRequest january = saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);
        LeaveRequest march = saveLeave(budi, "2027-03-01", "2027-03-05", LeaveStatus.PENDING);

        assertThat(search(null, null, null, FROM, null))
                .extracting(LeaveRequest::getId).containsExactlyInAnyOrder(january.getId(), march.getId());
        assertThat(search(null, null, null, null, TO))
                .extracting(LeaveRequest::getId).containsExactly(january.getId());
        assertThat(search(null, null, null, LocalDate.parse("2027-02-01"), null))
                .extracting(LeaveRequest::getId).containsExactly(march.getId());
    }

    @Test
    void returnsAnEmptyPageWhenNothingMatches() {
        saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);

        var page = leaveRequestRepository.search(
                ayu.getId(), finance.getId(), LeaveStatus.REJECTED, FROM, TO, PageRequest.of(0, 20));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
    }

    @Test
    void paginatesAndSortsOnTheRequestedField() {
        saveLeave(ayu, "2027-01-11", "2027-01-15", LeaveStatus.PENDING);
        saveLeave(budi, "2027-02-11", "2027-02-15", LeaveStatus.PENDING);
        saveLeave(citra, "2027-03-11", "2027-03-15", LeaveStatus.PENDING);

        var firstPage = leaveRequestRepository.search(null, null, null, null, null,
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "startDate")));

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent())
                .extracting(LeaveRequest::getStartDate)
                .containsExactly(LocalDate.parse("2027-03-11"), LocalDate.parse("2027-02-11"));

        var secondPage = leaveRequestRepository.search(null, null, null, null, null,
                PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "startDate")));

        assertThat(secondPage.getContent())
                .extracting(LeaveRequest::getStartDate)
                .containsExactly(LocalDate.parse("2027-01-11"));
    }

    private List<LeaveRequest> search(
            Long employeeId, Long departmentId, LeaveStatus status, LocalDate fromDate, LocalDate toDate) {
        return leaveRequestRepository
                .search(employeeId, departmentId, status, fromDate, toDate, PageRequest.of(0, 20))
                .getContent();
    }

    private Employee saveEmployee(String fullName, String email, Department department) {
        Employee employee = new Employee();
        employee.setFullName(fullName);
        employee.setEmail(email);
        employee.setDepartment(department);
        return employeeRepository.save(employee);
    }

    private LeaveRequest saveLeave(Employee employee, String startDate, String endDate, LeaveStatus status) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(LocalDate.parse(startDate));
        leave.setEndDate(LocalDate.parse(endDate));
        leave.setWorkingDays(1);
        leave.setReason("Seeded");
        leave.setStatus(status);
        return leaveRequestRepository.save(leave);
    }
}
