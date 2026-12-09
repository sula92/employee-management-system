# Employee–department microservices

Four Spring Boot applications demonstrate service discovery, gateway routing, persistence and HTTP communication. Employee Service owns `employee_db`; Department Service owns `department_db`. Neither service connects to the other's database. Department references are IDs, not JPA relationships.

| Application | Port | Responsibility |
|---|---:|---|
| Eureka Server | 8761 | Service registration and discovery |
| API Gateway | 8080 | Routes `/api/employees/**` and `/api/departments/**` |
| Employee Service | 8081 | Employee API, four Department Service clients |
| Department Service | 8082 | Department API |

Both data services have controller, service/impl, repository, entity, DTO, mapper, client, config and exception packages under `src/main/java/com/demo/{employee,department}`. Flyway migrations are in `src/main/resources/db/migration`. Each service has its own connection pool and database. The stack is Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0, Maven, PostgreSQL, Spring Data JPA/Hibernate, Flyway, ModelMapper, Lombok, Jakarta Validation, Actuator, SLF4J/Logback and Resilience4j. The Spring Cloud 2026.0.0 BOM specifies Boot 4.2.0 and includes OpenFeign and Resilience4j; Maven manages those versions.

## Database and configuration

Install Java 21, Maven and PostgreSQL. As a PostgreSQL administrator, create two databases with separate application owners. Replace the example roles and passwords with locally appropriate values:

```sql
CREATE ROLE employee_user LOGIN PASSWORD 'choose-a-local-password';
CREATE ROLE department_user LOGIN PASSWORD 'choose-another-local-password';
CREATE DATABASE employee_db OWNER employee_user;
CREATE DATABASE department_db OWNER department_user;
```

Set the environment variables shown in `.env.example` in **each application process's environment**. The `.env.example` file is documentation: Spring Boot does not automatically load a `.env` file. Do not commit credentials. For PowerShell, for example:

```powershell
$env:EMPLOYEE_DB_USERNAME = "employee_user"
$env:EMPLOYEE_DB_PASSWORD = "your-local-password"
$env:DEPARTMENT_DB_USERNAME = "department_user"
$env:DEPARTMENT_DB_PASSWORD = "your-local-password"
```

`EMPLOYEE_DB_URL` and `DEPARTMENT_DB_URL` default to their respective databases on `localhost:5432`; set them if needed. The service-specific `*_DB_DRIVER` and `*_DB_DIALECT` variables default to the PostgreSQL driver and dialect. `DB_POOL_SIZE` defaults to 10, and `DB_POOL_MIN_IDLE` defaults to the configured maximum; set the minimum no higher than the maximum. Hibernate validates the schema (`ddl-auto=validate`); it never creates or updates it. Flyway applies V1 tables, V2 indexes and V3 sample data once per database, recording versions and checksums in `flyway_schema_history`. V3 preserves the original demo's three employees and departments; employee sample last names are `Demo` and department codes are `ENG`, `HR`, and `FIN`. These migrations assume new, empty databases; never edit applied migrations.

The `local` profile enables formatted Hibernate SQL and SQL comments at DEBUG level; normal profiles do not enable SQL logging. SQL logging can expose data and should only be used locally. H2 is not included in these PostgreSQL services, so there is no H2 console to configure.

## Build and start

```powershell
mvn clean verify
mvn -pl eureka-server spring-boot:run
```

In separate terminals with the database environment variables set, start the other applications in this order:

```powershell
mvn -pl department-service spring-boot:run
mvn -pl employee-service spring-boot:run
mvn -pl api-gateway spring-boot:run
```

Wait for the services to appear at `http://localhost:8761`. They can start independently of the registry, but discovery-based calls require Eureka and registered instances. Actuator health is available at each application's `/actuator/health`.

## APIs

The gateway base URL is `http://localhost:8080`; direct service URLs use ports 8081 and 8082. Request and response DTOs are immutable Java records; mappers use explicit ModelMapper converters to construct records and map their components to entities. Successful creates return 201 and a `Location` header; deletes return 204. List and search endpoints return Spring Data pages and accept `page`, `size`, and `sort` (for example `?page=0&size=10&sort=lastName,asc`).

| Method | Path | Purpose |
|---|---|---|
| POST, GET | `/api/departments` | Create or list |
| GET, PUT, DELETE | `/api/departments/{id}` | Get, update or delete |
| GET | `/api/departments/{id}/employees` | Paginated employees in a department |
| GET | `/api/departments/search?name=eng` | Case-insensitive name search |
| POST, GET | `/api/employees` | Create or list |
| GET, PUT, DELETE | `/api/employees/{id}` | Get, update or delete |
| GET | `/api/employees/department/{departmentId}` | Employees in a department |
| GET | `/api/employees/search?lastName=demo` | Case-insensitive last-name search |

POST and PUT department:

```json
{"departmentName":"Operations","departmentCode":"OPS","description":"Operations team"}
```

Example response:

```json
{"id":4,"departmentName":"Operations","departmentCode":"OPS","description":"Operations team","createdAt":"2026-01-01T10:00:00","updatedAt":"2026-01-01T10:00:00"}
```

POST and PUT employee:

```json
{"firstName":"Jane","lastName":"Doe","email":"jane@example.com","designation":"Engineer","salary":85000.00,"departmentId":1}
```

Example response:

```json
{"id":4,"firstName":"Jane","lastName":"Doe","email":"jane@example.com","designation":"Engineer","salary":85000.00,"departmentId":1,"createdAt":"2026-01-01T10:00:00","updatedAt":"2026-01-01T10:00:00"}
```

Email, department code and department name are unique. Employee creation/update validates the department using Feign, Eureka and a separate circuit breaker; a missing department yields 400 and an unavailable Department Service yields 503. Constraint races and optimistic-lock conflicts yield 409. `@Version` protects concurrent database writes, but the API does not expose a version/ETag and therefore does not detect stale edits submitted after a previous update has already completed. Validation errors and exceptions use Spring `ProblemDetail`; sensitive database details and stack traces are not returned.

Before deletion, Department Service calls `GET /api/employees/department/{id}/exists` through service discovery. It returns 409 if employees exist and 503 if the check cannot be completed; it never deletes employees. **This is a best-effort cross-service check, not an atomic foreign key:** an employee can be created or moved after the check but before deletion. A production system requiring strict referential integrity needs a distributed consistency strategy (for example, coordinated deletion with a durable reservation/saga and reconciliation); this demo does not provide one.

`GET /api/departments/{id}/employees` first checks the department exists, then uses service discovery to request the corresponding page from Employee Service. For example, `GET /api/departments/1/employees?page=0&size=10&sort=lastName,asc` returns `content`, `number`, `size`, `totalElements`, `totalPages`, `numberOfElements`, `first`, `last` and `empty`. A department with no employees returns an empty page; a missing department returns 404, a rejected downstream request returns 400, and an unavailable or overloaded Employee Service returns 503. Requests exceeding the per-instance lookup rate limit return 429.

## Communication and resilience

For an explanation of the communication patterns, client choices and circuit breakers, see [Service-to-service communication notes](SERVICE_TO_SERVICE_COMMUNICATION.md).

All four demonstrations first load an employee, then call exactly `GET /api/departments/{departmentId}` through Eureka/LoadBalancer:

```powershell
curl.exe http://localhost:8080/api/employees/communication/rest-template/1
curl.exe http://localhost:8080/api/employees/communication/web-client/1
curl.exe http://localhost:8080/api/employees/communication/feign/1
curl.exe http://localhost:8080/api/employees/communication/rest-client/1
```

The combined response contains `employee`, `department`, `communicationClient`, `message` and `status`. WebClient is reactive-capable, but this MVC demonstration deliberately calls `.block()` and is **blocking**. RestTemplate is deprecated by Spring Boot's underlying Spring Framework but retained for comparison.

To exercise fallback, stop Department Service and repeat any communication request at least three times. Its independently named circuit breaker opens at the configured threshold; the response is 503 with the employee and an explicit unavailable message, not a fabricated department. Restart Department Service and wait for Eureka registration and the 10-second open-state interval before retrying. HTTP 404 from Department Service is reported as 404 rather than treated as an outage. Calls used for employee writes fail closed with 503 while the department cannot be checked.

## Tests and logs

`mvn clean verify` runs JUnit/Mockito service tests and MockMvc/controller/client tests. PostgreSQL repository integration tests are opt-in: configure both services to use **disposable test databases**, set `RUN_POSTGRES_TESTS=true`, and run `mvn clean verify`. Flyway runs against those databases; test transactions roll back their rows but migrations, seed data and sequence advancement remain. Docker/Testcontainers is not required.

Logback writes to the console and `logs/employee-service.log` and `logs/department-service.log`, relative to each process working directory, with daily rolling files. Logs include business operations, downstream failures and circuit transitions; they do not intentionally log request bodies, passwords or tokens. The `local` SQL profile can expose personal data and is not for production. This demo has no authentication or authorization and is not a production security configuration.
