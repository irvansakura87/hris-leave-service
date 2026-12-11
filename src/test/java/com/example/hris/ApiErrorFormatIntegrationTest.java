package com.example.hris;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A query parameter that cannot even be converted to its target type must still answer with the
 * project's standard error body, not with Spring's default one and never with HTTP 500.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiErrorFormatIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void reportsAnUnsupportedStatusAsAStandardErrorNamingTheAllowedValues() throws Exception {
        mockMvc.perform(get("/api/leaves").param("status", "CANCELLED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Request contains invalid values"))
                .andExpect(jsonPath("$.details.status").value(
                        "must be one of PENDING, APPROVED, REJECTED"));
    }

    @Test
    void reportsAMalformedDateAsAStandardErrorNamingTheExpectedFormat() throws Exception {
        mockMvc.perform(get("/api/leaves").param("fromDate", "31-01-2027"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details.fromDate").value("must be a date in yyyy-MM-dd format"));
    }

    @Test
    void reportsANonNumericPaginationValueAsAStandardError() throws Exception {
        mockMvc.perform(get("/api/leaves").param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details.size").value("must be a whole number"));
    }

    @Test
    void reportsANonNumericEmployeeIdAsAStandardError() throws Exception {
        mockMvc.perform(get("/api/leaves").param("employeeId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.employeeId").value("must be a whole number"));
    }

    @Test
    void keepsTheSameErrorBodyForValidationThatTheServiceItselfPerforms() throws Exception {
        mockMvc.perform(get("/api/leaves").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("page must not be negative"));
    }

    @Test
    void rejectsAnUnknownSortPropertyOnTheExistingEmployeeListingInsteadOfFailing() throws Exception {
        // The employee listing resolves a Pageable directly, so an unknown sort property reaches
        // Spring Data and raises PropertyReferenceException. Without a handler that is HTTP 500.
        mockMvc.perform(get("/api/employees").param("sort", "bogusField"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void stillServesTheExistingEmployeeListingWithValidPagination() throws Exception {
        mockMvc.perform(get("/api/employees").param("page", "0").param("size", "5").param("sort", "id,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }
}
