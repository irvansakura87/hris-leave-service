package com.example.hris;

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
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Web-layer test for {@code GET /api/leaves}. Drives the real controller, query-parameter
 * binding, bean validation, and the global exception handler through MockMvc, confirming
 * that valid requests return the required payload and that every invalid input is rejected
 * with HTTP 400 in the project's standard {@code ApiError} format (never HTTP 500).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LeaveRequestControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @BeforeEach
    void setUp() {
        leaveRequestRepository.deleteAll();
        employeeRepository.deleteAll();
        departmentRepository.deleteAll();

        Department finance = departmentRepository.save(new Department("Finance"));
        Employee ayu = new Employee();
        ayu.setFullName("Ayu Putri");
        ayu.setEmail("ayu@example.com");
        ayu.setPosition("Analyst");
        ayu.setAnnualLeaveBalance(12);
        ayu.setDepartment(finance);
        ayu = employeeRepository.save(ayu);

        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(ayu);
        leave.setStartDate(LocalDate.of(2027, 1, 11));
        leave.setEndDate(LocalDate.of(2027, 1, 15));
        leave.setWorkingDays(5);
        leave.setReason("Family matter");
        leave.setStatus(LeaveStatus.PENDING);
        leaveRequestRepository.save(leave);
    }

    @Test
    void returnsPagedPayloadWithRequiredFields() throws Exception {
        mvc.perform(get("/api/leaves"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").exists())
                .andExpect(jsonPath("$.content[0].employeeId").exists())
                .andExpect(jsonPath("$.content[0].employeeName").value("Ayu Putri"))
                .andExpect(jsonPath("$.content[0].startDate").value("2027-01-11"))
                .andExpect(jsonPath("$.content[0].endDate").value("2027-01-15"))
                .andExpect(jsonPath("$.content[0].workingDays").value(5))
                .andExpect(jsonPath("$.content[0].reason").value("Family matter"))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].createdAt").exists())
                .andExpect(jsonPath("$.content[0].decidedAt").doesNotExist());
    }

    @Test
    void returnsEmptyPageForValidFilterWithNoMatches() throws Exception {
        mvc.perform(get("/api/leaves").param("status", "APPROVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void rejectsSizeAboveMaximum() throws Exception {
        expectStandardBadRequest("size", "101");
    }

    @Test
    void rejectsNegativePage() throws Exception {
        expectStandardBadRequest("page", "-1");
    }

    @Test
    void rejectsUnsupportedStatus() throws Exception {
        expectStandardBadRequest("status", "FOO");
    }

    @Test
    void rejectsMalformedDate() throws Exception {
        expectStandardBadRequest("fromDate", "not-a-date");
    }

    @Test
    void rejectsUnsupportedSortField() throws Exception {
        expectStandardBadRequest("sort", "employeeName,asc");
    }

    @Test
    void rejectsReversedDateRange() throws Exception {
        mvc.perform(get("/api/leaves")
                        .param("fromDate", "2027-01-31")
                        .param("toDate", "2027-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    private void expectStandardBadRequest(String param, String value) throws Exception {
        mvc.perform(get("/api/leaves").param(param, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
