package com.demo.department.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.demo.department.exception.DepartmentInUseException;
import com.demo.department.exception.GlobalExceptionHandler;
import com.demo.department.exception.DownstreamUnavailableException;
import com.demo.department.exception.ResourceNotFoundException;
import com.demo.department.service.DepartmentService;
import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.dto.response.EmployeeResponseDTO;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DepartmentControllerTest {
    private final DepartmentService departments = mock(DepartmentService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void validatesAndReportsDeletionConflict() throws Exception {
        mvc.perform(post("/api/departments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"departmentName\":\"\",\"departmentCode\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
        doThrow(new DepartmentInUseException("Department has associated employees")).when(departments).deleteDepartment(1L);
        mvc.perform(delete("/api/departments/1")).andExpect(status().isConflict());
        verify(departments, never()).createDepartment(any());
    }

    @Test
    void deserializesValidRecordAndSerializesResponse() throws Exception {
        DepartmentRequestDTO request = new DepartmentRequestDTO("Engineering", "ENG", "Software");
        when(departments.createDepartment(request))
                .thenReturn(new DepartmentResponseDTO(7L, "Engineering", "ENG", "Software", null, null));
        mvc.perform(post("/api/departments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"departmentName\":\"Engineering\",\"departmentCode\":\"ENG\",\"description\":\"Software\"}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost/api/departments/7"))
                .andExpect(jsonPath("$.departmentName").value("Engineering"))
                .andExpect(jsonPath("$.departmentCode").value("ENG"))
                .andExpect(jsonPath("$.description").value("Software"));
        verify(departments).createDepartment(request);
    }

    @Test
    void returnsEmployeesAndForwardsPagination() throws Exception {
        var pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "lastName"));
        var employee = new EmployeeResponseDTO(7L, "Jane", "Doe", "jane@example.test", null, null, 1L, null, null);
        when(departments.getEmployeesByDepartmentId(1L, pageable))
                .thenReturn(CompletableFuture.completedFuture(
                        new EmployeePageResponseDTO(List.of(employee), 1, 2, 3L, 2, 1, false, true, false)));
        var result = mvc.perform(get("/api/departments/1/employees").param("page", "1").param("size", "2")
                        .param("sort", "lastName,desc")).andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].departmentId").value(1))
                .andExpect(jsonPath("$.number").value(1)).andExpect(jsonPath("$.totalElements").value(3));
        verify(departments).getEmployeesByDepartmentId(1L, pageable);
    }

    @Test
    void reportsMissingDepartmentAndUnavailableEmployeeService() throws Exception {
        when(departments.getEmployeesByDepartmentId(eq(99L), any()))
                .thenThrow(new ResourceNotFoundException("Department not found: 99"));
        when(departments.getEmployeesByDepartmentId(eq(1L), any()))
                .thenReturn(CompletableFuture.failedFuture(
                        new DownstreamUnavailableException("Employee lookup unavailable", new RuntimeException())));
        mvc.perform(get("/api/departments/99/employees")).andExpect(status().isNotFound());
        var result = mvc.perform(get("/api/departments/1/employees")).andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(result)).andExpect(status().isServiceUnavailable());
    }
}
