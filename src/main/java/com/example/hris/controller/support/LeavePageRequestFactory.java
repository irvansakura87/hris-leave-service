package com.example.hris.controller.support;

import com.example.hris.exception.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/**
 * Builds the {@link PageRequest} for the leave request listing out of the raw {@code page},
 * {@code size} and {@code sort} query parameters.
 *
 * <p>The listing takes these as plain request parameters instead of letting Spring resolve a
 * {@code Pageable} the way {@code EmployeeController} does. The resolver silently repairs invalid
 * input — a negative page index becomes {@code 0} and an oversized page size is clamped — which
 * makes it impossible to answer with HTTP 400 as the listing contract requires. Validating here
 * keeps that contract and documents each parameter individually in Swagger UI.
 *
 * <p>Sort fields are whitelisted: an unknown property would otherwise reach Hibernate and surface as
 * HTTP 500 rather than a client error.
 */
public final class LeavePageRequestFactory {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    /** Sortable response fields, by their entity property name. */
    private static final Set<String> SORTABLE_FIELDS =
            new TreeSet<>(Set.of("id", "createdAt", "decidedAt", "startDate", "endDate", "status", "workingDays"));

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");

    private LeavePageRequestFactory() {
    }

    /**
     * @param page zero-based page index; defaults to {@code 0} when absent
     * @param size page size; defaults to {@value #DEFAULT_PAGE_SIZE}, never above {@value #MAX_PAGE_SIZE}
     * @param sort zero or more {@code field} or {@code field,direction} expressions; defaults to
     *             {@code createdAt,desc}
     * @throws BusinessException with HTTP 400 for a negative page, a size outside
     *         {@code 1..}{@value #MAX_PAGE_SIZE}, or a sort expression naming an unsupported field
     */
    public static PageRequest create(Integer page, Integer size, List<String> sort) {
        return PageRequest.of(validatePage(page), validateSize(size), withStableTieBreak(parseSort(sort)));
    }

    private static int validatePage(Integer page) {
        if (page == null) {
            return 0;
        }
        if (page < 0) {
            throw badRequest("page must not be negative");
        }
        return page;
    }

    private static int validateSize(Integer size) {
        if (size == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw badRequest("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return size;
    }

    /**
     * Parses the sort parameter into orders.
     *
     * <p>Spring splits a {@code List<String>} request parameter on every comma, so
     * {@code sort=createdAt,desc} arrives as two elements rather than one expression, and
     * {@code sort=a,desc&sort=b,asc} arrives as four. The tokens are therefore flattened and read as
     * one stream in which a direction applies to the fields that precede it — the same meaning
     * Spring's own sort syntax gives them, and independent of how the client grouped the commas.
     */
    private static Sort parseSort(List<String> sort) {
        if (sort == null || sort.isEmpty()) {
            return DEFAULT_SORT;
        }

        List<Sort.Order> orders = new ArrayList<>();
        List<String> pendingFields = new ArrayList<>();
        for (String token : flatten(sort)) {
            if (isDirection(token)) {
                if (pendingFields.isEmpty()) {
                    throw badRequest("sort direction '" + token + "' must follow a field name");
                }
                Sort.Direction direction = Sort.Direction.valueOf(token.toUpperCase(Locale.ROOT));
                pendingFields.forEach(field -> orders.add(Sort.Order.by(field).with(direction)));
                pendingFields.clear();
            } else {
                pendingFields.add(validateSortField(token));
            }
        }
        pendingFields.forEach(field -> orders.add(Sort.Order.by(field).with(Sort.Direction.ASC)));

        return orders.isEmpty() ? DEFAULT_SORT : Sort.by(orders);
    }

    private static List<String> flatten(List<String> sort) {
        List<String> tokens = new ArrayList<>();
        for (String expression : sort) {
            if (expression == null || expression.isBlank()) {
                throw badRequest("sort must not be blank");
            }
            for (String token : expression.split(",", -1)) {
                tokens.add(token.trim());
            }
        }
        return tokens;
    }

    private static boolean isDirection(String token) {
        return "asc".equalsIgnoreCase(token) || "desc".equalsIgnoreCase(token);
    }

    private static String validateSortField(String field) {
        if (field.isBlank()) {
            throw badRequest("sort must not be blank");
        }
        if (!SORTABLE_FIELDS.contains(field)) {
            throw badRequest("sort field '" + field + "' is not supported; supported fields are "
                    + String.join(", ", SORTABLE_FIELDS));
        }
        return field;
    }

    /**
     * Appends {@code id} as the last order so that rows sharing the requested sort value keep a
     * stable position across pages; without it the same row can appear twice or not at all.
     */
    private static Sort withStableTieBreak(Sort sort) {
        for (Sort.Order order : sort) {
            if ("id".equals(order.getProperty())) {
                return sort;
            }
        }
        Sort.Direction lastDirection = Sort.Direction.ASC;
        for (Sort.Order order : sort) {
            lastDirection = order.getDirection();
        }
        return sort.and(Sort.by(lastDirection, "id"));
    }

    private static BusinessException badRequest(String message) {
        return new BusinessException(message, HttpStatus.BAD_REQUEST);
    }
}
