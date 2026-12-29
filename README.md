# Java Spring Boot REST API

Java 25, Spring Boot 4.0.1, Maven, PostgreSQL, Flyway and Kafka migration of
the sibling .NET API. The .NET project is unchanged.

## Docker Compose

Requires Docker with Compose v2 (or a compatible Podman Compose provider).
From this directory:

```powershell
$env:POSTGRES_PASSWORD = Read-Host 'Local database password'
$env:KEYCLOAK_ADMIN_PASSWORD = Read-Host 'Local Keycloak admin password'
docker compose up --build --wait --wait-timeout 180
```

Compose starts the non-root Java image, PostgreSQL 17, Kafka 4, topic
initialization and a development Keycloak realm. Flyway applies seven
versioned schema/seed migrations automatically before the API starts.
The sample data contains two projects, eleven sprints and six stories per
sprint. Sprint seed states depend on the database's date at first migration;
active sprint stories are Completed. Story sample text is deterministic
rather than the .NET seed's random text.

| Endpoint | Purpose |
| --- | --- |
| http://localhost:8080/swagger | Swagger UI |
| http://localhost:8080/openapi/v1.json | OpenAPI |
| http://localhost:8080/health | Anonymous application liveness |
| http://localhost:8080/ready | Anonymous database readiness |
| http://localhost:8080/metrics | Anonymous Prometheus metrics |
| http://localhost:8081/admin/ | Keycloak administration |

Ports bind only to localhost. Override `API_PORT`, `KEYCLOAK_PORT`,
`KAFKA_PORT` or `DATABASE_PORT` to avoid conflicts with the .NET stack.
`API_IMAGE` overrides the image tag. If Docker's BuildKit cannot run on your
Podman backend, use `podman build --format docker -t java-springboot-rest-api:local .`
then `docker compose up --no-build --wait --wait-timeout 180`.
PostgreSQL and Kafka use separate persistent volumes. `docker compose down`
stops this stack without deleting its data. Use the original database password
when restarting; changing it does not update an existing PostgreSQL volume.
Keycloak is ephemeral: recreating its container discards local realm edits.

Sign in to Keycloak with `admin` (or `KEYCLOAK_ADMIN_USERNAME`) and the
password supplied above. In the `projects-api` realm, create a user and set
a non-temporary password. The development `projects-api` public client permits
the password grant and adds the required audience. Obtain a token:

```powershell
$credentials = @{
    client_id = 'projects-api'
    grant_type = 'password'
    username = Read-Host 'Realm username'
    password = Read-Host 'Realm password'
}
$token = Invoke-RestMethod -Method Post `
    -Uri 'http://localhost:8081/realms/projects-api/protocol/openid-connect/token' `
    -Body $credentials
Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/projects' `
    -Headers @{ Authorization = "Bearer $($token.access_token)" }
Remove-Variable credentials, token
```

The development realm and password grant are not a production identity setup.
Use HTTPS, an appropriate OAuth flow, restricted management endpoints and
managed secrets in production. Do not commit passwords or tokens.

## Local Maven run

Requires JDK 25 and Maven 3.6.3+. Start dependencies with
`docker compose up -d database kafka-init keycloak`, then supply standard
Spring environment properties:

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/java_rest_api'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
$env:APP_AUTH_ISSUER = 'http://localhost:8081/realms/projects-api'
$env:APP_AUTH_JWKSETURI = "$($env:APP_AUTH_ISSUER)/protocol/openid-connect/certs"
$env:APP_AUTH_AUDIENCE = 'projects-api'
$env:SPRING_KAFKA_BOOTSTRAPSERVERS = 'localhost:9092'
$env:SPRING_KAFKA_PRODUCER_KEYSERIALIZER = 'org.apache.kafka.common.serialization.StringSerializer'
$env:SPRING_KAFKA_PRODUCER_VALUESERIALIZER = 'org.apache.kafka.common.serialization.StringSerializer'
$env:SPRING_KAFKA_PRODUCER_ACKS = 'all'
$env:SPRING_KAFKA_CONSUMER_KEYDESERIALIZER = 'org.apache.kafka.common.serialization.StringDeserializer'
$env:SPRING_KAFKA_CONSUMER_VALUEDESERIALIZER = 'org.apache.kafka.common.serialization.StringDeserializer'
$env:SPRING_KAFKA_CONSUMER_GROUPID = 'sprint-state-changed-stories'
$env:SPRING_KAFKA_CONSUMER_AUTOOFFSETRESET = 'earliest'
$env:SPRING_KAFKA_CONSUMER_ENABLEAUTOCOMMIT = 'false'
$env:SPRING_KAFKA_LISTENER_ACKMODE = 'record'
$env:MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE = 'health,prometheus'
$env:MANAGEMENT_ENDPOINTS_WEB_BASEPATH = '/'
$env:MANAGEMENT_ENDPOINTS_WEB_PATHMAPPING_HEALTH = 'ready'
$env:MANAGEMENT_ENDPOINTS_WEB_PATHMAPPING_PROMETHEUS = 'metrics'
$env:SPRINGDOC_APIDOCS_PATH = '/openapi/v1.json'
$env:SPRINGDOC_SWAGGERUI_PATH = '/swagger'
mvn spring-boot:run
```

Adjust ports if overridden in Compose. Application configuration file access
was restricted by organization policy during migration; no alternate
configuration file was created. Compose and this example supply configuration
through supported environment variables.

## API compatibility

- `/api/v1/projects`: CRUD using `displayName`; v1 responses omit `createdAt`.
- `/api/v2/projects`: CRUD using `name`; responses include UTC `createdAt`.
- `/api/v1/projects/{key}/sprints`: CRUD plus `PATCH /{id}/activate` and
  `PATCH /{id}/close`.
- `/api/v1/projects/{key}/stories`: CRUD plus `PATCH /{id}/status` and
  `PATCH /{id}/sprint` (explicit `{"sprintId":null}` unassigns).
- `/api/v1/projects/{key}/sprints/{id}/stories`: list stories ordered by ID.

Keys are exactly five uppercase letters. Project names and per-project sprint
names are case-insensitively unique. Story names receive the `{key}: ` prefix
once, with a total limit of 200 characters. Story points are optional and must
be 1, 2, 3, 5, 8, 13 or 20. Resource creation returns 201 and a Location header;
deletion returns 204. Invalid input, missing resources and conflicts return
400, 404 and 409 respectively.

Only New sprints activate, and only one sprint per project can be Active.
Only Active sprints with every story Completed can close. Stories cannot move
between sprints without unassignment or change assignments in closed sprints.
Manual status changes follow New -> In preparation -> Ready -> Development ->
Test -> Completed. Foreign keys restrict project/sprint deletion while
dependent resources exist.

Every API route requires a signed JWT with the configured issuer and audience.
Documentation, liveness, readiness and metrics are anonymous.

## Flyway and existing .NET databases

New deployments require an empty database. Flyway baseline-on-migrate remains
disabled, so an existing non-empty database without Flyway history fails
explicitly rather than being adopted automatically.

For a cutover, back up the database, stop writes and the .NET consumer, finish
all seven .NET migrations, and compare the schema with Java migrations V1-V3.
After verifying equivalence and the completed seed/data migrations, explicitly
baseline that database at Flyway version **7** using your Flyway administration
tool. This skips Java creation and seed migrations while preserving existing
data and EF history. Do not baseline a partial or incompatible schema.
No automated data transfer or destructive schema reset is performed.

Kafka uses the .NET camelCase `SprintStateChangedEvent` JSON format with the
sprint ID as message key. `APP_KAFKA_TOPIC` overrides `sprint-state-changed`;
the consumer group is `SPRING_KAFKA_CONSUMER_GROUPID`.
Activation events make sprint stories Ready; closure events make them Closed.
Offsets commit after successful transactional database processing. Failed
events are logged and retried indefinitely, blocking their partition until
resolved; there is no silent discard or dead-letter setup.

As in .NET, event publication precedes the sprint state database update.
Kafka and PostgreSQL are not atomically coordinated: publication can succeed
even if the subsequent database transaction fails. This is not an outbox.
Do not run both implementations' consumers during cutover.

Framework validation/problem details and Swagger UI differ from .NET/Scalar.
Metrics use standard Spring/Micrometer names rather than the .NET custom
metric names/tags. Aspire and the optional .NET development dashboards are
not ported.

## Tests and CI

```powershell
mvn -B -ntp verify
```

Failsafe runs `CatalogIT` with `@SpringBootTest` on a real HTTP port and
Testcontainers PostgreSQL and Kafka. No external database, broker or identity
server is needed. Tests use generated RSA-signed JWTs and a real decoder, not
mock authentication. They verify migration/seed application and repeat startup,
v1/v2 CRUD shapes, validation boundaries, database uniqueness/deletion rules,
project scoping, sprint/story lifecycle, and Kafka delivery/idempotence.
Docker must be reachable; missing Docker fails tests rather than skipping them.
`mvn test` alone does not run integration tests. `mvn -DskipTests package`
produces the runnable JAR without running tests.

GitHub CI runs Java 25 `mvn verify`, uploads test reports, builds the Docker
image, starts Compose with ephemeral passwords and smoke-tests it. A separate
CodeQL workflow analyzes Java, and Dependabot tracks Maven, Docker and Actions.
