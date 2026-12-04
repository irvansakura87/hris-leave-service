# Technical Test: HRIS Leave Service

## Objective

Extend the existing HRIS service by implementing a new feature. This assessment evaluates the candidate's ability to develop REST APIs with Spring Boot, build JPA queries, validate input, and write automated tests.

**Language and framework:** Java 25, Spring Boot, Spring Data JPA  
**Local database:** H2  
**Base package:** `com.example.hris`

## Running the project

Ensure that JDK 25 and Maven are installed. From the project directory, start the application:

```shell
mvn spring-boot:run
```

Swagger UI is available at `http://localhost:8080/swagger-ui/index.html`.

The default database is an in-memory H2 instance. All data is cleared when the application stops.

## Existing functionality

- Create employees and retrieve a paginated employee list with an optional department filter.
- Submit, approve, and reject leave requests.
- Validate leave balances, working days, and overlapping leave periods.

Do not change the behavior of existing endpoints unless required by the task implementation. Document the rationale for any such changes and include regression tests.

## Required task: Leave request listing API

Implement a new endpoint:

```http
GET /api/leaves
```

This endpoint will allow HR staff and managers to review leave requests. Implement the required controller, service, repository/query, and DTOs in accordance with the project's existing conventions.

### Query parameters

All filters are optional and can be combined:

| Parameter | Type | Description |
|---|---|---|
| `employeeId` | `Long` | Restrict results to requests submitted by this employee. |
| `departmentId` | `Long` | Restrict results to employees in this department. |
| `status` | `PENDING`, `APPROVED`, or `REJECTED` | Filter by leave request status. |
| `fromDate` | `yyyy-MM-dd` | Start of the search period. |
| `toDate` | `yyyy-MM-dd` | End of the search period. |
| `page` | integer | Zero-based page index. |
| `size` | integer | Page size; default is 20, maximum is 100. |
| `sort` | string | Sort field and direction, for example `createdAt,desc`. |

When date filters are used, include leave requests whose date range overlaps the search period: `leave.startDate <= toDate` and `leave.endDate >= fromDate`. If both dates are provided, `fromDate` must not be later than `toDate`.

Example:

```http
GET /api/leaves?employeeId=1&status=PENDING&fromDate=2027-01-01&toDate=2027-01-31&page=0&size=20&sort=createdAt,desc
```

Apply all supplied filters together using logical AND. If no records match, return HTTP 200 with an empty page. Invalid input—including a reversed date range, an unsupported status, a negative page index, or a page size outside the range 1–100—must return HTTP 400 using the project's standard error response format.

### Response format

Return a paginated response using Spring Data's page structure or an equivalent representation. Each item in `content` must include at least:

```json
{
  "id": 10,
  "employeeId": 1,
  "employeeName": "Ayu Putri",
  "startDate": "2027-01-11",
  "endDate": "2027-01-15",
  "workingDays": 5,
  "reason": "Family matter",
  "status": "PENDING",
  "createdAt": "2026-12-01T10:00:00",
  "decidedAt": null
}
```

## Acceptance criteria

- The endpoint returns only leave requests matching all supplied filters.
- Pagination and sorting work as specified; the page size does not exceed 100.
- Date filtering follows the overlap rule defined above.
- Invalid input returns HTTP 400 and does not result in HTTP 500.
- A valid employee or department ID with no matching requests returns an empty page, not a server error.
- Loading employee details for page results does not introduce an N+1 query pattern.
- The endpoint and its filters are documented in Swagger UI.
- Existing endpoints continue to work as before.

## Expected tests

Add tests that cover at least:

1. Listing requests without filters, including pagination.
2. Filtering by employee, department, and status.
3. Combining multiple filters in one request.
4. Date-range overlap behavior, including boundary dates.
5. Empty results and invalid date ranges.
6. Invalid pagination values and the maximum page-size constraint.
