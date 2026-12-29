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
- `/api/v1/projects/{key}/sprints/{sprint-id}/stories`: list stories ordered by ID.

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

### Local SonarQube

The optional `sonar` Compose profile runs SonarQube Community Build with its
own PostgreSQL database and persistent volumes. Normal Compose startup and CI
do not start these services.

```powershell
$env:POSTGRES_PASSWORD = Read-Host 'Local database password'
$env:SONAR_DB_PASSWORD = Read-Host 'SonarQube database password'
docker compose --profile sonar up -d --wait --wait-timeout 600 sonarqube
```

Open http://localhost:9000, sign in with the initial `admin` / `admin`
credentials, and change the admin password. Create a local project with key
`java-springboot-rest-api` and generate a project analysis token under
**My Account > Security**.

From the repository root, with JDK 25, Maven and Docker available:

```powershell
$env:SONAR_TOKEN = Read-Host 'SonarQube analysis token'
try {
    mvn -B -ntp clean verify sonar:sonar
} finally {
    Remove-Item Env:\SONAR_TOKEN
}
```

The pinned Maven scanner uses the installed JDK 25 rather than downloading a
separate JRE, and analyzes Java sources, compiled classes and tests.
It does not run during a normal Maven build. Its default URL is explicitly
`http://localhost:9000` so scans do not go to SonarQube Cloud. Override it with
`"-Dsonar.host.url=http://localhost:9001"` if you set `SONAR_PORT=9001`, and use
`"-Dsonar.projectKey=your-project-key"` for a different project.
Test coverage is not reported unless you separately configure a JaCoCo XML
report. To fail the scan when the quality gate fails, add
`"-Dsonar.qualitygate.wait=true"`.

SonarQube needs additional Docker VM memory and Elasticsearch host limits:
`vm.max_map_count` must be at least `524288` and `fs.file-max` at least
`131072`. Configure these on the Linux Docker host/VM if startup logs report
insufficient limits; do not disable Elasticsearch bootstrap checks.
Use `docker compose --profile sonar logs sonarqube` to diagnose startup.

Stop just the Sonar services with
`docker compose --profile sonar stop sonarqube sonar-database`.
Their data survives restarts. Reuse the original database password; changing
an environment variable does not change an existing PostgreSQL user's password.
If `SONAR_DB_PASSWORD` is omitted, it uses `POSTGRES_PASSWORD`.
The `community` image tag tracks releases; follow SonarQube's upgrade guidance
before pulling a newer image for an existing database. This setup binds only
to localhost and is intended for local development, not production hosting.

### Insomnia API tests

Import the relevant YAML collection into Insomnia:

| Collection | Request order | Coverage |
| --- | --- | --- |
| [Projects v1](insomnia/projects-v1.yaml) | 00-12 | CRUD, validation, authentication, duplicate conflicts |
| [Projects v2](insomnia/projects-v2.yaml) | 00-12 | CRUD, validation, authentication, duplicate conflicts, creation timestamps |
| [Sprints v1](insomnia/sprints-v1.yaml) | 00-17 | CRUD, date validation, uniqueness, activation and closure |
| [Stories v1](insomnia/stories-v1.yaml) | 00-27 | CRUD, points validation, status transitions, sprint assignment and listing |

Each collection uses a portable workspace ID so Insomnia 11.2.0 also imports
the base environment when importing into an existing collection. If you
previously imported a version with an empty environment, re-import this file.
Open **Manage Environments > Base Environment** and select the JSON editor
if the key-value table is empty; the defaults are stored as JSON environment data.
Start the local API and Keycloak, then create a user in the `projects-api`
realm with a non-temporary password as described above.

Create a private sub-environment with `username` and `password` for that realm
user (not the Keycloak admin). Override `base_url` and `keycloak_url` if needed.
Select that environment and run the collection's requests **in numbered order**
using the collection runner. After-response scripts test authentication,
version-specific response fields, validation, duplicate conflicts, and project CRUD.
Request 00 obtains and stores the access token automatically.

Each run creates a random five-letter test project. The sprint and story
collections also create their own sprints and stories; no seeded IDs are needed.
Cleanup is included at the end: project request 11, sprint requests 14 and 16,
or story requests 22, 24 and 26. If interrupted, run the relevant delete requests
for successfully created resources in child-to-parent order before restarting.
Do not add unrelated sprints or stories to the test project. These tests change data:
use a local development instance only. Keep credentials and tokens in a
private environment and do not commit exports containing them.

### Maven integration tests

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
