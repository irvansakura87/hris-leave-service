package com.example.hris.service;

import com.example.hris.dto.EmployeeRequest;
import com.example.hris.dto.EmployeeResponse;
import com.example.hris.entity.Department;
import com.example.hris.entity.Employee;
import com.example.hris.exception.BusinessException;
import com.example.hris.exception.ResourceNotFoundException;
import com.example.hris.repository.DepartmentRepository;
import com.example.hris.repository.EmployeeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;

    public EmployeeService(EmployeeRepository employeeRepository, DepartmentRepository departmentRepository) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        if (employeeRepository.existsByEmailIgnoreCase(request.email())) {
            throw new BusinessException("Email is already registered", HttpStatus.CONFLICT);
        }

        Department department = departmentRepository.findByNameIgnoreCase(request.departmentName().trim())
                .orElseGet(() -> departmentRepository.save(new Department(request.departmentName().trim())));

        Employee manager = request.managerId() == null ? null : employeeRepository.findById(request.managerId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Manager not found with id " + request.managerId()));

        Employee employee = new Employee();
        employee.setFullName(request.fullName().trim());
        employee.setEmail(request.email().trim().toLowerCase());
        employee.setPosition(request.position() == null ? null : request.position().trim());
        employee.setDepartment(department);
        employee.setManager(manager);
        employee.setAnnualLeaveBalance(request.annualLeaveBalance() == null ? 12 : request.annualLeaveBalance());

        try {
            return toResponse(employeeRepository.save(employee));
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException("Email is already registered", HttpStatus.CONFLICT);
        }
    }

    @Transactional(readOnly = true)
    public Page<EmployeeResponse> findAll(Long departmentId, Pageable pageable) {
        Page<Employee> employees = departmentId == null
                ? employeeRepository.findAll(pageable)
                : employeeRepository.findByDepartmentId(departmentId, pageable);
        return employees.map(EmployeeService::toResponse);
    }

    private static EmployeeResponse toResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getFullName(),
                employee.getEmail(),
                employee.getPosition(),
                employee.getDepartment().getName(),
                employee.getManager() == null ? null : employee.getManager().getId(),
                employee.getAnnualLeaveBalance());
    }
}
