package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.hris.controller.support.LeavePageRequestFactory;
import com.example.hris.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/**
 * Covers the pagination contract of the leave request listing: defaults, the 1..100 size bound, the
 * sort field whitelist, and that every invalid value maps to HTTP 400 instead of being repaired.
 */
class LeavePageRequestFactoryTest {

    @Test
    void appliesDefaultsWhenNoPaginationParameterIsSupplied() {
        PageRequest pageRequest = LeavePageRequestFactory.create(null, null, null);

        assertThat(pageRequest.getPageNumber()).isZero();
        assertThat(pageRequest.getPageSize()).isEqualTo(20);
        assertThat(pageRequest.getSort()).containsExactly(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    @Test
    void acceptsTheBoundaryValuesOfTheAllowedPageSize() {
        assertThat(LeavePageRequestFactory.create(0, 1, null).getPageSize()).isEqualTo(1);
        assertThat(LeavePageRequestFactory.create(0, 100, null).getPageSize()).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101, 1000, Integer.MAX_VALUE})
    void rejectsAPageSizeOutsideOneToOneHundred(int size) {
        assertThatThrownBy(() -> LeavePageRequestFactory.create(0, size, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("size must be between 1 and 100")
                .extracting(exception -> ((BusinessException) exception).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, -20, Integer.MIN_VALUE})
    void rejectsANegativePageIndexInsteadOfCoercingItToZero(int page) {
        assertThatThrownBy(() -> LeavePageRequestFactory.create(page, 20, null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("page must not be negative")
                .extracting(exception -> ((BusinessException) exception).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void parsesFieldAndDirectionAndDefaultsToAscendingWhenTheDirectionIsOmitted() {
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("createdAt,desc")).getSort())
                .containsExactly(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("startDate")).getSort())
                .containsExactly(Sort.Order.asc("startDate"), Sort.Order.asc("id"));
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("startDate,DESC")).getSort())
                .containsExactly(Sort.Order.desc("startDate"), Sort.Order.desc("id"));
    }

    @Test
    void supportsSeveralSortExpressionsAndSeveralFieldsInOneExpression() {
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("status,asc", "createdAt,desc")).getSort())
                .containsExactly(
                        Sort.Order.asc("status"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("startDate,endDate,desc")).getSort())
                .containsExactly(
                        Sort.Order.desc("startDate"), Sort.Order.desc("endDate"), Sort.Order.desc("id"));
    }

    @Test
    void readsSortTheSameWayWhateverSpringDoesToTheCommas() {
        // Spring splits a List<String> request parameter on every comma, so "createdAt,desc" reaches
        // the factory as two elements and "status,asc&createdAt,desc" as four. Every grouping of the
        // same tokens must mean the same thing.
        Sort expected = Sort.by(Sort.Order.asc("status"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

        assertThat(LeavePageRequestFactory.create(0, 20, List.of("status,asc", "createdAt,desc")).getSort())
                .isEqualTo(expected);
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("status", "asc", "createdAt", "desc")).getSort())
                .isEqualTo(expected);
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("status,asc,createdAt,desc")).getSort())
                .isEqualTo(expected);

        assertThat(LeavePageRequestFactory.create(0, 20, List.of("createdAt", "desc")).getSort())
                .containsExactly(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    @Test
    void rejectsADirectionThatDoesNotFollowAFieldName() {
        assertThatThrownBy(() -> LeavePageRequestFactory.create(0, 20, List.of("desc")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("sort direction 'desc' must follow a field name")
                .extracting(exception -> ((BusinessException) exception).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> LeavePageRequestFactory.create(0, 20, List.of("createdAt,desc,asc")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("must follow a field name");
    }

    @Test
    void doesNotAppendTheTieBreakWhenIdIsAlreadySorted() {
        assertThat(LeavePageRequestFactory.create(0, 20, List.of("id,asc")).getSort())
                .containsExactly(Sort.Order.asc("id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"employeeName", "employee.fullName", "reason", "CREATEDAT", "createdat", "' or 1=1"})
    void rejectsASortFieldOutsideTheWhitelistInsteadOfLettingItReachTheDatabase(String field) {
        assertThatThrownBy(() -> LeavePageRequestFactory.create(0, 20, List.of(field + ",desc")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("is not supported")
                .extracting(exception -> ((BusinessException) exception).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", ",", ",desc"})
    void rejectsABlankSortExpression(String expression) {
        assertThatThrownBy(() -> LeavePageRequestFactory.create(0, 20, List.of(expression)))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
