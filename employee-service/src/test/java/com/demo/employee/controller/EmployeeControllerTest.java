package com.demo.employee.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.demo.employee.dto.response.DepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeDepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.exception.GlobalExceptionHandler;
import com.demo.employee.exception.ResourceNotFoundException;
import com.demo.employee.service.DepartmentCommunicationService;
import com.demo.employee.service.EmployeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class EmployeeControllerTest {
    private final EmployeeService employees = mock(EmployeeService.class);
    private final DepartmentCommunicationService communication = mock(DepartmentCommunicationService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new EmployeeController(employees, communication))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void validatesRequestsAndHandlesMissingEmployee() throws Exception {
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"\",\"email\":\"bad\",\"departmentId\":0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
        when(employees.getEmployeeById(99L)).thenThrow(new ResourceNotFoundException("Employee not found"));
        mvc.perform(get("/api/employees/99")).andExpect(status().isNotFound());
        verify(employees, never()).createEmployee(any());
    }

    @Test
    void deserializesValidRecordAndSerializesResponse() throws Exception {
        EmployeeRequestDTO request = new EmployeeRequestDTO("Jane", "Doe", "jane@example.test",
                "Engineer", new BigDecimal("1234.50"), 2L);
        when(employees.createEmployee(request)).thenReturn(new EmployeeResponseDTO(7L, "Jane", "Doe",
                "jane@example.test", "Engineer", new BigDecimal("1234.50"), 2L, null, null));
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Jane\",\"lastName\":\"Doe\",\"email\":\"jane@example.test\","
                        + "\"designation\":\"Engineer\",\"salary\":1234.50,\"departmentId\":2}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost/api/employees/7"))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.departmentId").value(2))
                .andExpect(jsonPath("$.salary").value(1234.50));
        verify(employees).createEmployee(request);
    }

    @Test
    void routesAllFourClientsAndReturnsFallbackStatus() throws Exception {
        EmployeeResponseDTO employee = new EmployeeResponseDTO(1L, null, null, null, null, null, null, null, null);
        DepartmentResponseDTO department = new DepartmentResponseDTO(1L, "Engineering", "ENG", null, null, null);
        when(communication.callUsingRestTemplate(1L))
                .thenReturn(new EmployeeDepartmentResponseDTO(employee, department, "restTemplate", null, 200));
        when(communication.callUsingWebClient(1L))
                .thenReturn(new EmployeeDepartmentResponseDTO(employee, department, "webClient", null, 200));
        when(communication.callUsingFeign(1L))
                .thenReturn(new EmployeeDepartmentResponseDTO(employee, department, "feignClient", null, 200));
        when(communication.callUsingRestClient(1L))
                .thenReturn(new EmployeeDepartmentResponseDTO(employee, null, "restClient", "Department Service unavailable", 503));
        mvc.perform(get("/api/employees/communication/rest-template/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.communicationClient").value("restTemplate"));
        mvc.perform(get("/api/employees/communication/web-client/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.communicationClient").value("webClient"));
        mvc.perform(get("/api/employees/communication/feign/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.communicationClient").value("feignClient"));
        mvc.perform(get("/api/employees/communication/rest-client/1")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Department Service unavailable"));
    }
}
