package com.demo.department.client;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.demo.department.controller.DepartmentController;
import com.demo.department.exception.GlobalExceptionHandler;
import com.demo.department.service.DepartmentService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot.retry.autoconfigure.RetryAutoConfiguration;
import io.github.resilience4j.springboot.bulkhead.autoconfigure.BulkheadAutoConfiguration;
import io.github.resilience4j.springboot.ratelimiter.autoconfigure.RateLimiterAutoConfiguration;
import io.github.resilience4j.springboot.timelimiter.autoconfigure.TimeLimiterAutoConfiguration;
import io.github.resilience4j.springboot.scheduled.threadpool.autoconfigure.ContextAwareScheduledThreadPoolAutoConfiguration;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import com.demo.department.exception.DownstreamUnavailableException;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JAutoConfiguration;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import org.springframework.web.client.RestTemplate;

class EmployeeLookupCircuitBreakerTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, CircuitBreakerAutoConfiguration.class,
                    RetryAutoConfiguration.class, BulkheadAutoConfiguration.class, RateLimiterAutoConfiguration.class,
                    TimeLimiterAutoConfiguration.class, ContextAwareScheduledThreadPoolAutoConfiguration.class,
                    Resilience4JAutoConfiguration.class))
            .withPropertyValues("resilience4j.circuitbreaker.instances.employeeLookup.sliding-window-size=2",
                    "resilience4j.circuitbreaker.instances.employeeLookup.minimum-number-of-calls=2",
                    "resilience4j.circuitbreaker.instances.employeeLookup.wait-duration-in-open-state=60s",
                    "resilience4j.retry.instances.employeeLookup.wait-duration=1ms")
            .withUserConfiguration(ClientConfiguration.class);

    @Test
    void proxyIgnoresClientErrorsAndMapsFailuresAndOpenCircuit() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            assertTrue(AopUtils.isAopProxy(client));
            assertNull(context.getBean(Resilience4JCircuitBreakerFactory.class).getBulkheadProvider());
            CircuitBreaker breaker = context.getBean(CircuitBreakerRegistry.class).circuitBreaker("employeeLookup");
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            server.expect(request -> {}).andRespond(withStatus(HttpStatus.BAD_REQUEST));
            for (int i = 0; i < 6; i++) {
                server.expect(request -> {}).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
            }
            DepartmentService departments = mock(DepartmentService.class);
            when(departments.getEmployeesByDepartmentId(anyLong(), any(Pageable.class)))
                    .thenAnswer(invocation -> client.findByDepartment(invocation.getArgument(0), invocation.getArgument(1)));
            var mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
                    .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                    .setControllerAdvice(new GlobalExceptionHandler()).build();

            assertStatus(mvc, 400);
            assertEquals(0, breaker.getMetrics().getNumberOfBufferedCalls());
            assertStatus(mvc, 503);
            assertEquals(1, breaker.getMetrics().getNumberOfFailedCalls());
            assertStatus(mvc, 503);
            assertEquals(CircuitBreaker.State.OPEN, breaker.getState());
            assertStatus(mvc, 503);
            server.verify();
        });
    }

    @Test
    void retriesTransientFailureThenReturnsEmployeePage() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            CircuitBreaker breaker = context.getBean(CircuitBreakerRegistry.class).circuitBreaker("employeeLookup");
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            server.expect(request -> {}).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
            server.expect(request -> {}).andRespond(withSuccess("""
                    {"content":[],"number":0,"size":20,"totalElements":0,"totalPages":0,
                    "numberOfElements":0,"first":true,"last":true,"empty":true}
                    """, MediaType.APPLICATION_JSON));
            assertTrue(client.findByDepartment(1L, org.springframework.data.domain.PageRequest.of(0, 20))
                    .toCompletableFuture().join().empty());
            assertEquals(1, breaker.getMetrics().getNumberOfSuccessfulCalls());
            assertEquals(0, breaker.getMetrics().getNumberOfFailedCalls());
            server.verify();
        });
    }

    @Test
    void retriesConnectionErrorsAndDoesNotRetryInvalidResponses() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            for (int i = 0; i < 3; i++) {
                server.expect(request -> {}).andRespond(request -> { throw new IOException("connection failed"); });
            }
            server.expect(request -> {}).andRespond(withSuccess("{\"content\":[]}", MediaType.APPLICATION_JSON));
            DepartmentService departments = mock(DepartmentService.class);
            when(departments.getEmployeesByDepartmentId(anyLong(), any(Pageable.class)))
                    .thenAnswer(invocation -> client.findByDepartment(invocation.getArgument(0), invocation.getArgument(1)));
            var mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
                    .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                    .setControllerAdvice(new GlobalExceptionHandler()).build();
            assertStatus(mvc, 503);
            assertStatus(mvc, 503);
            server.verify();
        });
    }

    @Test
    void rateLimiterRejectsExcessRequests() {
        contextRunner.withPropertyValues(
                "resilience4j.ratelimiter.instances.employeeLookup.limit-for-period=2",
                "resilience4j.ratelimiter.instances.employeeLookup.limit-refresh-period=1h").run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            for (int i = 0; i < 2; i++) {
                server.expect(request -> {}).andRespond(withSuccess("""
                        {"content":[],"number":0,"size":20,"totalElements":0,"totalPages":0,
                        "numberOfElements":0,"first":true,"last":true,"empty":true}
                        """, MediaType.APPLICATION_JSON));
            }
            DepartmentService departments = mock(DepartmentService.class);
            when(departments.getEmployeesByDepartmentId(anyLong(), any(Pageable.class)))
                    .thenAnswer(invocation -> client.findByDepartment(invocation.getArgument(0), invocation.getArgument(1)));
            var mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
                    .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                    .setControllerAdvice(new GlobalExceptionHandler()).build();
            assertStatus(mvc, 200);
            assertStatus(mvc, 200);
            assertStatus(mvc, 429);
            assertEquals(2, context.getBean(CircuitBreakerRegistry.class).circuitBreaker("employeeLookup")
                    .getMetrics().getNumberOfSuccessfulCalls());
            server.verify();
        });
    }

    @Test
    void bulkheadRejectsTheEleventhConcurrentLookup() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            var bulkhead = context.getBean(BulkheadRegistry.class).bulkhead("employeeLookup");
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            CountDownLatch entered = new CountDownLatch(10);
            CountDownLatch release = new CountDownLatch(1);
            for (int i = 0; i < 10; i++) {
                server.expect(request -> {}).andRespond(request -> {
                    entered.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) {
                            throw new IOException("test release timed out");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IOException(ex);
                    }
                    return withSuccess("""
                            {"content":[],"number":0,"size":20,"totalElements":0,"totalPages":0,
                            "numberOfElements":0,"first":true,"last":true,"empty":true}
                            """, MediaType.APPLICATION_JSON).createResponse(request);
                });
            }
            try {
                var pageable = org.springframework.data.domain.PageRequest.of(0, 20);
                var calls = new java.util.ArrayList<CompletionStage<com.demo.department.dto.response.EmployeePageResponseDTO>>();
                for (int i = 0; i < 10; i++) {
                    calls.add(client.findByDepartment(1L, pageable));
                }
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertEquals(0, bulkhead.getMetrics().getAvailableConcurrentCalls());
                CompletionException failure = assertThrows(CompletionException.class,
                        () -> client.findByDepartment(1L, pageable).toCompletableFuture().join());
                assertInstanceOf(io.github.resilience4j.bulkhead.BulkheadFullException.class, failure.getCause());
                DepartmentService departments = mock(DepartmentService.class);
                when(departments.getEmployeesByDepartmentId(anyLong(), any(Pageable.class)))
                        .thenAnswer(invocation -> client.findByDepartment(invocation.getArgument(0), invocation.getArgument(1)));
                var mvc = MockMvcBuilders.standaloneSetup(new DepartmentController(departments))
                        .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                        .setControllerAdvice(new GlobalExceptionHandler()).build();
                assertStatus(mvc, 503);
                assertEquals(0, context.getBean(CircuitBreakerRegistry.class).circuitBreaker("employeeLookup")
                        .getMetrics().getNumberOfFailedCalls());
                release.countDown();
                for (var call : calls) {
                    assertTrue(call.toCompletableFuture().get(5, TimeUnit.SECONDS).empty());
                }
                server.verify();
            } finally {
                release.countDown();
            }
        });
    }

    @Test
    void timeoutDoesNotReleasePermitWhileBlockingHttpStillRuns() {
        contextRunner.withPropertyValues("resilience4j.timelimiter.instances.employeeLookup.timeout-duration=100ms",
                "resilience4j.bulkhead.instances.employeeLookup.max-concurrent-calls=1").run(context -> {
            assertNull(context.getStartupFailure());
            EmployeeLookupClient client = context.getBean(EmployeeLookupClient.class);
            var bulkhead = context.getBean(BulkheadRegistry.class).bulkhead("employeeLookup");
            MockRestServiceServer server = MockRestServiceServer.bindTo(context.getBean(RestTemplate.class)).build();
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch completed = new CountDownLatch(1);
            server.expect(request -> {}).andRespond(request -> {
                entered.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) {
                        throw new IOException("test release timed out");
                    }
                    return withSuccess("""
                            {"content":[],"number":0,"size":20,"totalElements":0,"totalPages":0,
                            "numberOfElements":0,"first":true,"last":true,"empty":true}
                            """, MediaType.APPLICATION_JSON).createResponse(request);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IOException(ex);
                } finally {
                    completed.countDown();
                }
            });
            try {
                var call = client.findByDepartment(1L, org.springframework.data.domain.PageRequest.of(0, 20));
                assertTrue(entered.await(2, TimeUnit.SECONDS));
                CompletionException failure = assertThrows(CompletionException.class, () -> call.toCompletableFuture().join());
                assertInstanceOf(DownstreamUnavailableException.class, failure.getCause());
                assertInstanceOf(TimeoutException.class, failure.getCause().getCause());
                assertEquals(0, bulkhead.getMetrics().getAvailableConcurrentCalls());
                release.countDown();
                assertTrue(completed.await(2, TimeUnit.SECONDS));
                server.verify();
            } finally {
                release.countDown();
            }
        });
    }

    private static void assertStatus(MockMvc mvc, int expected) throws Exception {
        MvcResult result = mvc.perform(get("/api/departments/1/employees")).andReturn();
        if (result.getRequest().isAsyncStarted()) {
            mvc.perform(asyncDispatch(result)).andExpect(status().is(expected));
        } else {
            assertEquals(expected, result.getResponse().getStatus());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ClientConfiguration {
        @Bean
        RestTemplate employeeRestTemplate() {
            return new RestTemplate();
        }

        @Bean
        EmployeeLookupWorker employeeLookupWorker(RestTemplate employeeRestTemplate) {
            return new EmployeeLookupWorker(employeeRestTemplate);
        }

        @Bean("employeeLookupExecutor")
        ThreadPoolTaskExecutor employeeLookupExecutor() {
            ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
            executor.setCorePoolSize(20);
            executor.setMaxPoolSize(20);
            executor.setQueueCapacity(0);
            return executor;
        }

        @Bean
        EmployeeLookupClient employeeLookupClient(EmployeeLookupWorker worker, Executor employeeLookupExecutor) {
            return new EmployeeLookupClient(worker, employeeLookupExecutor);
        }
    }
}
