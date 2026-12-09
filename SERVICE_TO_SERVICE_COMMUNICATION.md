# Microservice service-to-service communication

## What is it?

Service-to-service communication is the exchange of information between independently deployed services. Each service owns its business logic and data. A service that needs data owned by another service uses a published contract rather than querying the other service's database.

In this project, Employee Service owns `employee_db` and Department Service owns `department_db`. An employee stores a `departmentId`, not a JPA relationship to a department. Employee Service uses HTTP to retrieve department details.

## Synchronous and asynchronous communication

**Synchronous communication** uses a request and response: the caller waits for the other service to answer. HTTP/REST is useful when the caller needs an immediate result, but it introduces runtime dependencies, network latency and the possibility of cascading failures.

**Asynchronous communication** sends messages or events through a broker. The sender does not wait for the consumer to complete its work. This can reduce temporal coupling and support eventual consistency, but requires careful handling of retries, duplicate messages, ordering and delivery failures. Examples include Kafka and RabbitMQ; neither is configured in this demo.

The four examples here use synchronous HTTP request/response semantics. WebClient supports non-blocking I/O, but the project's MVC demonstration calls `.block()` and therefore waits for the response.

## Communication flow in this project

```text
Client
  |
  | GET /api/employees/communication/{client}/{employeeId}
  v
API Gateway (:8080) -- Eureka + LoadBalancer --> Employee Service (:8081)
                                                 |
                                                 | 1. Read employee
                                                 v
                                              employee_db
                                                 |
                                                 | 2. Read departmentId
                                                 | 3. GET /api/departments/{departmentId}
                                                 |    via Eureka + LoadBalancer
                                                 v
                                            Department Service (:8082)
                                                 |
                                                 | 4. Read department
                                                 v
                                             department_db
```

Employee Service combines the two DTOs and returns the result to the client. The gateway handles the incoming request; the internal Employee-to-Department HTTP call goes directly to a discovered Department Service instance, not through the gateway.

### Service discovery and load balancing

Applications register their addresses with **Eureka** on port 8761. Employee Service uses the logical name `department-service` in `http://department-service/api/departments/{id}` rather than a fixed host and port. Spring Cloud LoadBalancer resolves that service name to a registered instance. This supports multiple instances and changing addresses.

Registration and discovery caches refresh periodically, so a newly started or stopped instance may not be visible immediately. A temporary 503 during startup does not necessarily mean the service is permanently unavailable.

## Four HTTP client approaches

| Client | Style | How the demo uses it |
|---|---|---|
| **RestTemplate** | Imperative, blocking | Calls `getForObject`; retained for comparison despite deprecation in the current Spring Framework. |
| **WebClient** | Reactive-capable | Calls `retrieve().bodyToMono(...)`; the demo calls `.block()` because its controller is Spring MVC. |
| **OpenFeign** | Declarative | An annotated Java interface describes the department endpoint; Spring creates the client. |
| **RestClient** | Imperative, blocking | Uses a fluent API and `retrieve().body(...)`; the modern synchronous option. |

These are alternative client APIs, not four different Department Service endpoints. All request `GET /api/departments/{departmentId}` and use `DepartmentResponseDTO`.

Relevant code:

- `employee-service/src/main/java/com/demo/employee/service/DepartmentCommunicationService.java`
- `employee-service/src/main/java/com/demo/employee/client/DepartmentFeignClient.java`
- `employee-service/src/main/java/com/demo/employee/config/HttpClientConfig.java`
- `employee-service/src/main/java/com/demo/employee/controller/EmployeeController.java`

## Try the endpoints

Start Eureka, the two data services and the gateway as described in `README.md`. The initial Flyway migrations provide employee `1` and department `1` on new databases. In PowerShell, run:

```powershell
curl.exe http://localhost:8080/api/employees/communication/rest-template/1
curl.exe http://localhost:8080/api/employees/communication/web-client/1
curl.exe http://localhost:8080/api/employees/communication/feign/1
curl.exe http://localhost:8080/api/employees/communication/rest-client/1
```

The last number is an **employee ID**, not a department ID. Employee Service looks up the employee and uses its `departmentId` for the downstream request. Replace `8080` with `8081` to call Employee Service directly.

A successful response has this shape (timestamps and values depend on the database):

```json
{
  "employee": {
    "id": 1,
    "firstName": "Alice",
    "lastName": "Demo",
    "email": "alice@example.com",
    "designation": null,
    "salary": null,
    "departmentId": 1,
    "createdAt": "2026-01-01T10:00:00",
    "updatedAt": "2026-01-01T10:00:00"
  },
  "department": {
    "id": 1,
    "departmentName": "Engineering",
    "departmentCode": "ENG",
    "description": "Software development department",
    "createdAt": "2026-01-01T10:00:00",
    "updatedAt": "2026-01-01T10:00:00"
  },
  "communicationClient": "restTemplate",
  "message": null,
  "status": 200
}
```

## Failures, timeouts and circuit breakers

Network calls can fail because an instance is down, a request times out, or the downstream service returns an error. Timeouts bound how long a caller waits; circuit breakers prevent repeatedly calling an unhealthy dependency.

The four communication examples use separate Resilience4j circuit breakers: `restTemplate`, `webClient`, `feignClient` and `restClient`.

1. **Closed:** calls are allowed and outcomes are recorded in a sliding window.
2. **Open:** calls are rejected immediately after the failure threshold is reached.
3. **Half-open:** after a wait, a limited number of trial calls determine whether to close or reopen the circuit.

For each demonstration, the configured window holds five calls, the failure rate is assessed after at least three calls, the failure threshold is 50%, and the open-state wait is 10 seconds. An outage, timeout, empty downstream response or open circuit produces a **503** response containing the employee, a null department and an unavailable message. A downstream 404 becomes 404; other downstream 4xx responses become 400. A missing employee is returned as 404 before the department call.

To try the fallback, stop Department Service and repeat one communication request. Eureka and LoadBalancer caches may briefly retain the old instance; after failures the selected circuit opens. Restart Department Service, allow time for discovery to refresh and the open-state wait to pass, then retry. Check the Employee Service logs for circuit state transitions.

## Data consistency and business operations

Employee creation and update validate `departmentId` by calling Department Service through Feign with a separate `departmentValidation` circuit breaker. If the department is missing, the request fails with 400; if validation cannot safely be performed, it fails with 503.

For `GET /api/departments/{id}/employees`, Department Service checks the department exists, then returns an asynchronous response while a bounded worker pool performs the blocking, load-balanced RestTemplate call to `GET /api/employees/department/{id}`. The `employeeLookup` annotations apply these per-instance protections:

- `@RateLimiter` allows 100 requests per one-second period and immediately returns 429 when exhausted.
- `@CircuitBreaker` counts one final outcome per request; its fallback reports exhausted transient failures, a timeout or an open circuit as 503.
- `@TimeLimiter` limits the complete asynchronous lookup to 20 seconds. This does not guarantee cancellation of blocking HTTP; the worker and bulkhead permit remain occupied until the call actually finishes.
- `@Bulkhead` permits 10 concurrent lookups, including their retries, and immediately rejects excess work with 503. The dedicated executor has 20 threads and no queue; executor saturation also returns 503.
- `@Retry` makes up to three attempts, 250 ms apart, for HTTP 5xx or connection failures. Downstream 4xx responses are neither retried nor counted as circuit failures and return 400. Invalid responses return 503 without retry.

The HTTP client retains its 3-second connection and read timeouts; the overall time limit also includes retries. Pagination and sorting are forwarded, and an empty page is returned when there are no employees. Limits are local to each Department Service instance, not shared across instances.

Before deleting a department, Department Service asks Employee Service whether employees reference it. It rejects deletion with 409 when employees exist and fails closed with 503 if the check is unavailable. This check is **not atomic across services**: an employee may be created or moved after the check but before deletion. A strict guarantee requires a distributed consistency strategy such as a coordinated workflow with durable state and reconciliation.

## Design considerations

- Keep service contracts explicit and version changes carefully; avoid exposing persistence entities.
- Use timeouts, appropriate fallbacks and circuit breakers; never present unavailable data as a real record.
- Avoid long chains of synchronous calls, which amplify latency and failure dependencies.
- Use retries selectively for transient failures; protect non-idempotent operations from duplicate effects.
- Correlate requests across services using tracing and structured logs, without logging secrets or sensitive data.
- Protect service endpoints and service-to-service traffic with authentication, authorization and transport security in production; this demo does not implement these controls.
