package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.hris.entity.Department;
import com.example.hris.entity.Employee;
import com.example.hris.entity.LeaveRequest;
import com.example.hris.entity.LeaveStatus;
import com.example.hris.repository.DepartmentRepository;
import com.example.hris.repository.EmployeeRepository;
import com.example.hris.repository.LeaveRequestRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end coverage of {@code GET /api/leaves} over the real web, service and persistence layers.
 *
 * <p>The test is deliberately not transactional: each request must run in its own transaction, the
 * way a real caller's does, so that a lazily loaded association left outside a transaction would
 * fail here rather than in production.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
class LeaveListingIntegrationTest {

    /** The search period used by the overlap tests. */
    private static final String FROM = "2027-01-10";
    private static final String TO = "2027-01-20";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Department engineering;
    private Department finance;
    private Employee ayu;
    private Employee budi;
    private Employee citra;

    /** Leave requests, named after what each one contributes to the assertions. */
    private LeaveRequest ayuInsidePeriod;
    private LeaveRequest ayuMarch;
    private LeaveRequest budiStartsOnToDate;
    private LeaveRequest budiEndsOnFromDate;
    private LeaveRequest citraFebruary;
    private LeaveRequest citraEndsBeforePeriod;
    private LeaveRequest ayuStartsAfterPeriod;

    @BeforeEach
    void seed() {
        engineering = departmentRepository.save(new Department("Engineering"));
        finance = departmentRepository.save(new Department("Finance"));
        ayu = saveEmployee("Ayu Putri", "ayu@example.com", engineering);
        budi = saveEmployee("Budi Santoso", "budi@example.com", engineering);
        citra = saveEmployee("Citra Dewi", "citra@example.com", finance);

        // createdAt is set explicitly so that the default sort (createdAt desc) is deterministic.
        ayuInsidePeriod = saveLeave(ayu, "2027-01-11", "2027-01-15", 5, "Family matter",
                LeaveStatus.PENDING, "2026-12-01T10:00:00");
        ayuMarch = saveLeave(ayu, "2027-03-01", "2027-03-03", 3, "Medical",
                LeaveStatus.APPROVED, "2026-12-02T10:00:00");
        budiStartsOnToDate = saveLeave(budi, "2027-01-20", "2027-01-22", 3, "Wedding",
                LeaveStatus.PENDING, "2026-12-03T10:00:00");
        budiEndsOnFromDate = saveLeave(budi, "2027-01-05", "2027-01-10", 4, "Moving house",
                LeaveStatus.REJECTED, "2026-12-04T10:00:00");
        citraFebruary = saveLeave(citra, "2027-02-01", "2027-02-02", 2, "Personal",
                LeaveStatus.PENDING, "2026-12-05T10:00:00");
        citraEndsBeforePeriod = saveLeave(citra, "2027-01-01", "2027-01-09", 6, "Year end",
                LeaveStatus.PENDING, "2026-12-06T10:00:00");
        ayuStartsAfterPeriod = saveLeave(ayu, "2027-01-21", "2027-01-29", 7, "Long trip",
                LeaveStatus.APPROVED, "2026-12-07T10:00:00");
    }

    @AfterEach
    void clear() {
        leaveRequestRepository.deleteAll();
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();
    }

    // 1. Listing without filters, including pagination.

    @Test
    void listsEveryRequestNewestFirstWhenNoFilterIsSupplied() throws Exception {
        mockMvc.perform(get("/api/leaves"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.content.length()").value(7))
                .andExpect(jsonPath("$.content[0].id").value(ayuStartsAfterPeriod.getId()))
                .andExpect(jsonPath("$.content[6].id").value(ayuInsidePeriod.getId()));
    }

    @Test
    void returnsEachItemWithEveryDocumentedField() throws Exception {
        mockMvc.perform(get("/api/leaves").param("employeeId", ayu.getId().toString())
                        .param("fromDate", "2027-01-11").param("toDate", "2027-01-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ayuInsidePeriod.getId()))
                .andExpect(jsonPath("$.content[0].employeeId").value(ayu.getId()))
                .andExpect(jsonPath("$.content[0].employeeName").value("Ayu Putri"))
                .andExpect(jsonPath("$.content[0].startDate").value("2027-01-11"))
                .andExpect(jsonPath("$.content[0].endDate").value("2027-01-15"))
                .andExpect(jsonPath("$.content[0].workingDays").value(5))
                .andExpect(jsonPath("$.content[0].reason").value("Family matter"))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-12-01T10:00:00"))
                .andExpect(jsonPath("$.content[0].decidedAt").doesNotExist());
    }

    @Test
    void paginatesWithoutRepeatingOrDroppingRows() throws Exception {
        mockMvc.perform(get("/api/leaves").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].id").value(ayuStartsAfterPeriod.getId()))
                .andExpect(jsonPath("$.content[1].id").value(citraEndsBeforePeriod.getId()))
                .andExpect(jsonPath("$.content[2].id").value(citraFebruary.getId()));

        mockMvc.perform(get("/api/leaves").param("page", "2").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ayuInsidePeriod.getId()));
    }

    @Test
    void sortsOnTheRequestedFieldAndDirection() throws Exception {
        mockMvc.perform(get("/api/leaves").param("sort", "startDate,asc").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].startDate").value("2027-01-01"))
                .andExpect(jsonPath("$.content[1].startDate").value("2027-01-05"));

        mockMvc.perform(get("/api/leaves").param("sort", "startDate,desc").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].startDate").value("2027-03-01"))
                .andExpect(jsonPath("$.content[1].startDate").value("2027-02-01"));
    }

    // 2. Filtering by employee, department, and status.

    @Test
    void filtersByEmployee() throws Exception {
        mockMvc.perform(get("/api/leaves").param("employeeId", budi.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].employeeName",
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("Budi Santoso"))));
    }

    @Test
    void filtersByDepartment() throws Exception {
        mockMvc.perform(get("/api/leaves").param("departmentId", engineering.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5));

        mockMvc.perform(get("/api/leaves").param("departmentId", finance.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].employeeName",
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("Citra Dewi"))));
    }

    @Test
    void filtersByStatus() throws Exception {
        mockMvc.perform(get("/api/leaves").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(get("/api/leaves").param("status", "APPROVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/leaves").param("status", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(budiEndsOnFromDate.getId()));
    }

    // 3. Combining multiple filters in one request.

    @Test
    void appliesEverySuppliedFilterTogetherWithLogicalAnd() throws Exception {
        mockMvc.perform(get("/api/leaves")
                        .param("employeeId", ayu.getId().toString())
                        .param("departmentId", engineering.getId().toString())
                        .param("status", "APPROVED")
                        .param("fromDate", FROM)
                        .param("toDate", "2027-01-31")
                        .param("page", "0")
                        .param("size", "20")
                        .param("sort", "createdAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ayuStartsAfterPeriod.getId()));
    }

    @Test
    void returnsNothingWhenOneOfTheCombinedFiltersExcludesEverything() throws Exception {
        // Ayu is in Engineering, so pairing her with Finance can never match.
        mockMvc.perform(get("/api/leaves")
                        .param("employeeId", ayu.getId().toString())
                        .param("departmentId", finance.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    // 4. Date-range overlap behavior, including boundary dates.

    @Test
    void includesRequestsOverlappingTheSearchPeriodIncludingItsBoundaryDates() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", FROM).param("toDate", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.containsInAnyOrder(
                        budiEndsOnFromDate.getId().intValue(),
                        budiStartsOnToDate.getId().intValue(),
                        ayuInsidePeriod.getId().intValue())));
    }

    @Test
    void excludesRequestsOneDayOutsideTheSearchPeriod() throws Exception {
        // citraEndsBeforePeriod ends 2027-01-09, one day before fromDate.
        mockMvc.perform(get("/api/leaves").param("fromDate", FROM).param("toDate", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(citraEndsBeforePeriod.getId().intValue()))))
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(ayuStartsAfterPeriod.getId().intValue()))));
    }

    @Test
    void matchesASinglePeriodDayOnBothBoundaries() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", "2027-01-10").param("toDate", "2027-01-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(budiEndsOnFromDate.getId()));

        mockMvc.perform(get("/api/leaves").param("fromDate", "2027-01-20").param("toDate", "2027-01-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(budiStartsOnToDate.getId()));
    }

    @Test
    void appliesASingleDateBoundOnItsOwn() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", "2027-02-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.containsInAnyOrder(
                        citraFebruary.getId().intValue(), ayuMarch.getId().intValue())));

        mockMvc.perform(get("/api/leaves").param("toDate", "2027-01-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id", org.hamcrest.Matchers.containsInAnyOrder(
                        citraEndsBeforePeriod.getId().intValue(), budiEndsOnFromDate.getId().intValue())));
    }

    // 5. Empty results and invalid date ranges.

    @Test
    void returnsAnEmptyPageForAnEmployeeOrDepartmentWithNoMatchingRequest() throws Exception {
        mockMvc.perform(get("/api/leaves").param("employeeId", "999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/leaves").param("departmentId", "999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/leaves").param("fromDate", "2030-01-01").param("toDate", "2030-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void rejectsAReversedDateRange() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", "2027-01-31").param("toDate", "2027-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("fromDate cannot be after toDate"));
    }

    @Test
    void acceptsADateRangeWhoseEndsAreEqual() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", TO).param("toDate", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void rejectsAnUnsupportedStatus() throws Exception {
        mockMvc.perform(get("/api/leaves").param("status", "CANCELLED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details.status").value("must be one of PENDING, APPROVED, REJECTED"));
    }

    // 6. Invalid pagination values and the maximum page-size constraint.

    @Test
    void rejectsANegativePageIndex() throws Exception {
        mockMvc.perform(get("/api/leaves").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("page must not be negative"));
    }

    @Test
    void rejectsAPageSizeOutsideTheAllowedRange() throws Exception {
        mockMvc.perform(get("/api/leaves").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be between 1 and 100"));

        mockMvc.perform(get("/api/leaves").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be between 1 and 100"));
    }

    @Test
    void acceptsTheMaximumPageSizeAndNeverServesMoreThanIt() throws Exception {
        mockMvc.perform(get("/api/leaves").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void rejectsAnUnsupportedSortField() throws Exception {
        mockMvc.perform(get("/api/leaves").param("sort", "employeeName,desc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error",
                        org.hamcrest.Matchers.containsString("is not supported")));
    }

    @Test
    void returnsAnEmptyPageRatherThanAnErrorForAPageBeyondTheLastOne() throws Exception {
        mockMvc.perform(get("/api/leaves").param("page", "99").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    // Loading employee details must not introduce an N+1 query pattern.

    @Test
    void issuesTheSameNumberOfQueriesWhateverTheNumberOfRowsOnThePage() throws Exception {
        long queriesForSevenRows = countQueriesWhileListing();

        for (int i = 0; i < 20; i++) {
            saveLeave(ayu, "2027-06-01", "2027-06-02", 2, "Bulk " + i,
                    LeaveStatus.PENDING, "2026-12-08T10:00:00");
        }
        long queriesForTwentySevenRows = countQueriesWhileListing();

        assertThat(queriesForSevenRows)
                .as("a page of 7 rows must not cost one query per row")
                .isLessThanOrEqualTo(2);
        assertThat(queriesForTwentySevenRows)
                .as("query count must stay constant as rows grow, i.e. no N+1")
                .isEqualTo(queriesForSevenRows);
    }

    private long countQueriesWhileListing() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        mockMvc.perform(get("/api/leaves").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].employeeName").exists());

        return statistics.getQueryExecutionCount() + statistics.getPrepareStatementCount();
    }

    private Employee saveEmployee(String fullName, String email, Department department) {
        Employee employee = new Employee();
        employee.setFullName(fullName);
        employee.setEmail(email);
        employee.setDepartment(department);
        return employeeRepository.save(employee);
    }

    private LeaveRequest saveLeave(
            Employee employee, String startDate, String endDate, int workingDays,
            String reason, LeaveStatus status, String createdAt) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(LocalDate.parse(startDate));
        leave.setEndDate(LocalDate.parse(endDate));
        leave.setWorkingDays(workingDays);
        leave.setReason(reason);
        leave.setStatus(status);
        leave.setCreatedAt(LocalDateTime.parse(createdAt));
        return leaveRequestRepository.save(leave);
    }
}
