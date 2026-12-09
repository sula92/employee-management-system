package com.demo.department.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.demo.department.exception.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

class EmployeeLookupClientTest {
    private MockRestServiceServer server;
    private EmployeeLookupWorker client;

    @BeforeEach
    void setUp() {
        RestTemplate template = new RestTemplate();
        server = MockRestServiceServer.bindTo(template).build();
        client = new EmployeeLookupWorker(template);
    }

    @Test
    void callsEmployeeServiceWithPaginationAndSortAndReadsPage() {
        server.expect(request -> {
            assertEquals(HttpMethod.GET, request.getMethod());
            assertEquals("employee-service", request.getURI().getHost());
            assertEquals("/api/employees/department/42", request.getURI().getPath());
            var params = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
            assertEquals("2", params.getFirst("page"));
            assertEquals("5", params.getFirst("size"));
            assertEquals(2, params.get("sort").size());
            assertEquals("lastName,desc", params.get("sort").get(0));
            assertEquals("id,asc", params.get("sort").get(1));
        }).andRespond(withSuccess("""
                {"content":[{"id":7,"firstName":"Jane","lastName":"Doe","email":"jane@example.test",
                "designation":"Engineer","salary":1234.50,"departmentId":42,
                "createdAt":"2026-01-01T10:00:00","updatedAt":"2026-01-02T10:00:00"}],
                "pageable":{"pageNumber":2},"number":2,"size":5,"totalElements":11,
                "totalPages":3,"numberOfElements":1,"first":false,"last":true,"empty":false,
                "sort":{"sorted":true}}
                """, MediaType.APPLICATION_JSON));
        var page = client.findByDepartment(42L, PageRequest.of(2, 5,
                Sort.by(Sort.Order.desc("lastName"), Sort.Order.asc("id"))));
        assertEquals(7L, page.content().get(0).id());
        assertEquals(42L, page.content().get(0).departmentId());
        assertEquals("2026-01-01T10:00", page.content().get(0).createdAt().toString());
        assertEquals(11, page.totalElements());
        assertEquals(3, page.totalPages());
        server.verify();
    }

    @Test
    void returnsAnEmptyPageWithoutTreatingItAsAnOutage() {
        server.expect(request -> {}).andRespond(withSuccess("""
                {"content":[],"number":0,"size":20,"totalElements":0,"totalPages":0,
                "numberOfElements":0,"first":true,"last":true,"empty":true}
                """, MediaType.APPLICATION_JSON));
        assertTrue(client.findByDepartment(1L, PageRequest.of(0, 20)).content().isEmpty());
        server.verify();
    }

    @Test
    void reportsDownstreamErrorsAndEmptyResponse() {
        server.expect(request -> {}).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(request -> {}).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(request -> {}).andRespond(withSuccess());
        server.expect(request -> {}).andRespond(withSuccess("{\"content\":[]}", MediaType.APPLICATION_JSON));
        var pageable = PageRequest.of(0, 20);
        assertThrows(HttpClientErrorException.class, () -> client.findByDepartment(1L, pageable));
        assertThrows(HttpServerErrorException.class, () -> client.findByDepartment(1L, pageable));
        assertThrows(DownstreamUnavailableException.class, () -> client.findByDepartment(1L, pageable));
        assertThrows(DownstreamUnavailableException.class, () -> client.findByDepartment(1L, pageable));
        server.verify();
    }
}
