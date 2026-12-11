package com.example.hris;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.hris.dto.LeaveSearchCriteria;
import com.example.hris.entity.LeaveStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LeaveSearchCriteriaTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    private LeaveSearchCriteria pagination(Integer page, Integer size) {
        return new LeaveSearchCriteria(null, null, null, null, null, page, size, null);
    }

    @Test
    void noFiltersAndNoPaginationIsValid() {
        assertThat(validator.validate(pagination(null, null))).isEmpty();
    }

    @Test
    void fullyPopulatedCriteriaIsValid() {
        LeaveSearchCriteria criteria = new LeaveSearchCriteria(
                1L,
                2L,
                LeaveStatus.PENDING,
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 31),
                0,
                20,
                "createdAt,desc");
        assertThat(validator.validate(criteria)).isEmpty();
    }

    @Test
    void sizeBoundariesOneAndHundredAreValid() {
        assertThat(validator.validate(pagination(0, 1))).isEmpty();
        assertThat(validator.validate(pagination(0, 100))).isEmpty();
    }

    @Test
    void negativePageIsRejected() {
        Set<ConstraintViolation<LeaveSearchCriteria>> violations = validator.validate(pagination(-1, 20));
        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("page");
    }

    @Test
    void sizeBelowMinimumIsRejected() {
        Set<ConstraintViolation<LeaveSearchCriteria>> violations = validator.validate(pagination(0, 0));
        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("size");
    }

    @Test
    void sizeAboveMaximumIsRejected() {
        Set<ConstraintViolation<LeaveSearchCriteria>> violations = validator.validate(pagination(0, 101));
        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("size");
    }
}
