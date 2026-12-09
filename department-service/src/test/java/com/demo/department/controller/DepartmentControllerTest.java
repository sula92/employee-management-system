package com.demo.department.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.demo.department.exception.DepartmentInUseException;
import com.demo.department.exception.GlobalExceptionHandler;
import com.demo.department.service.DepartmentService;
import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DepartmentControllerTest {
    private final DepartmentService departments = mock(DepartmentService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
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
}
