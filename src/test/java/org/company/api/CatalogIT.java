package org.company.api;

import java.net.URI;
import java.net.http.*;
import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.*;
import java.util.List;
import java.util.UUID;
import org.company.api.controllers.v1.models.ProjectPayload;
import org.company.api.controllers.v1.models.StoryPayload;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.auth.issuer=https://test.example/issuer",
        "app.auth.jwk-set-uri=https://test.example/certs",
        "app.auth.audience=projects-api",
        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.value-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.acks=all",
        "spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.consumer.value-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.consumer.enable-auto-commit=false",
        "spring.kafka.consumer.group-id=catalog-integration",
        "spring.kafka.listener.ack-mode=record",
        "management.endpoints.web.exposure.include=health,prometheus",
        "management.endpoints.web.base-path=/",
        "management.endpoints.web.path-mapping.health=ready",
        "management.endpoints.web.path-mapping.prometheus=metrics",
        "springdoc.api-docs.path=/openapi/v1.json",
        "springdoc.swagger-ui.path=/swagger"
})
@Import(CatalogIT.TestJwtConfiguration.class)
class CatalogIT {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.0.0");
    private static final KeyPair KEYS = keys();
    private static final RSAKey SIGNING_KEY = new RSAKey.Builder((RSAPublicKey) KEYS.getPublic())
            .privateKey((RSAPrivateKey) KEYS.getPrivate()).keyID("integration-test").build();
    private static final JwtEncoder ENCODER = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(SIGNING_KEY)));
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    @LocalServerPort int port;
    @Autowired JdbcClient db;
    @Autowired JsonMapper json;
    @Autowired KafkaTemplate<String, String> kafka;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfiguration {
        @Bean
        @Primary
        JwtDecoder testDecoder() {
            var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEYS.getPublic()).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer("https://test.example/issuer"),
                    SecurityConfiguration.audienceValidator("projects-api")));
            return decoder;
        }
    }

    private static KeyPair keys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @BeforeAll
    static void migrationsAndSeedsAreAppliedOnce(@Autowired Flyway flyway, @Autowired JdbcClient db) {
        assertThat(flyway.info().applied()).hasSize(7);
        assertThat(db.sql("SELECT count(*) FROM \"Projects\"").query(Integer.class).single()).isEqualTo(2);
        assertThat(db.sql("SELECT count(*) FROM \"Sprints\"").query(Integer.class).single()).isEqualTo(11);
        assertThat(db.sql("SELECT count(*) FROM stories").query(Integer.class).single()).isEqualTo(66);
        assertThat(db.sql("""
                SELECT count(*) FROM stories s JOIN "Sprints" p ON s.sprint_id = p."Id"
                WHERE p."State" = 'Active' AND s.status <> 'Completed'
                """).query(Integer.class).single()).isZero();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        assertThat(db.sql("SELECT count(*) FROM stories").query(Integer.class).single()).isEqualTo(66);
        flyway.validate();
    }

    @BeforeEach
    void reset() {
        db.sql("TRUNCATE stories, \"Sprints\", \"Projects\"").update();
    }

    private String token(String issuer, String audience, Instant expires) {
        return ENCODER.encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
                .issuer(issuer).subject("integration-user").audience(List.of(audience))
                .issuedAt(Instant.now().minusSeconds(300)).expiresAt(expires).build())).getTokenValue();
    }

    private HttpResponse<String> request(String method, String path, String body, String bearer) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json");
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        return http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> request(String method, String path, String body) throws Exception {
        return request(method, path, body, token("https://test.example/issuer", "projects-api", Instant.now().plusSeconds(300)));
    }

    private JsonNode success(String method, String path, String body, int status) throws Exception {
        var response = request(method, path, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return json.readTree(response.body());
    }

    private void project(String key, String name) throws Exception {
        success("POST", "/api/v1/projects", json.writeValueAsString(new ProjectPayload(name, "Description", key)), 201);
    }

    private int sprint(String key, String name) throws Exception {
        return success("POST", "/api/v1/projects/" + key + "/sprints", """
                {"name":"%s","startDate":"2027-01-01","endDate":"2027-01-14"}
                """.formatted(name), 201).get("id").asInt();
    }

    private int story(String key) throws Exception {
        return success("POST", "/api/v1/projects/" + key + "/stories",
                "{\"name\":\"Implement API\",\"description\":\"\",\"storyPoints\":5}", 201).get("id").asInt();
    }

    @Test
    void existingNonemptyDatabaseIsNotAutomaticallyBaselined() {
        db.sql("CREATE SCHEMA adoption_probe").update();
        try {
            db.sql("CREATE TABLE adoption_probe.existing (id integer)").update();
            var existing = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                    .defaultSchema("adoption_probe").load();
            assertThatThrownBy(existing::migrate).isInstanceOf(FlywayException.class).hasMessageContaining("non-empty");
            assertThat(db.sql("SELECT to_regclass('adoption_probe.existing') IS NOT NULL").query(Boolean.class).single()).isTrue();
        } finally {
            db.sql("DROP SCHEMA adoption_probe CASCADE").update();
        }
    }

    @Test
    void anonymousHealthDocsAndMetricsButProtectedApi() throws Exception {
        assertThat(request("GET", "/api/v1/projects", null, null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/api/v2/projects", null, null).statusCode()).isEqualTo(401);
        var health = request("GET", "/health", null, null);
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(json.readTree(health.body()).get("status").asText()).isEqualTo("healthy");
        assertThat(request("GET", "/ready", null, null).statusCode()).isEqualTo(200);
        var metrics = request("GET", "/metrics", null, null);
        assertThat(metrics.statusCode()).isEqualTo(200);
        assertThat(metrics.body()).contains("jvm_memory_used_bytes");
        var docs = request("GET", "/openapi/v1.json", null, null);
        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat(json.readTree(docs.body()).at("/components/securitySchemes/Bearer/scheme").asText()).isEqualTo("bearer");
        assertThat(json.readTree(docs.body()).at(
                "/paths/~1api~1v1~1projects~1{key}/get/responses/200/content/*~1*/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ProjectModel");
        JsonNode apiDocs = json.readTree(docs.body());
        String projectV2Path = "/paths/~1api~1v2~1projects";
        for (String operation : List.of("/get", "/post", "~1{key}/get", "~1{key}/put", "~1{key}/delete")) {
            assertThat(apiDocs.at(projectV2Path + operation + "/description").asText()).isNotBlank();
        }
        assertThat(apiDocs.at(projectV2Path + "~1{key}/get/responses/200/content/*~1*/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ProjectModelV2");
        assertThat(apiDocs.at(projectV2Path + "/post/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ProjectPayloadV2");
        assertThat(apiDocs.at(projectV2Path + "~1{key}/put/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ProjectUpdatePayloadV2");
        JsonNode v1Properties = apiDocs.at("/components/schemas/ProjectModel/properties");
        assertThat(v1Properties.has("displayName")).isTrue();
        assertThat(v1Properties.has("name")).isFalse();
        assertThat(v1Properties.has("createdAt")).isFalse();
        JsonNode v2Properties = apiDocs.at("/components/schemas/ProjectModelV2/properties");
        assertThat(v2Properties.has("name")).isTrue();
        assertThat(v2Properties.has("createdAt")).isTrue();
        assertThat(v2Properties.has("displayName")).isFalse();
        for (String operation : List.of(
                "~1api~1v1~1projects/get", "~1api~1v1~1projects/post",
                "~1api~1v1~1projects~1{key}/get", "~1api~1v1~1projects~1{key}/put",
                "~1api~1v1~1projects~1{key}/delete")) {
            assertThat(apiDocs.at("/paths/" + operation + "/description").asText()).isNotBlank();
        }
        assertThat(apiDocs.get("tags")).anySatisfy(tag -> {
            assertThat(tag.get("name").asText()).isEqualTo("Projects v1");
            assertThat(tag.get("description").asText()).isNotBlank();
        });
        String sprintPath = "/paths/~1api~1v1~1projects~1{project-key}~1sprints";
        for (String operation : List.of("/get", "/post", "~1{id}/get", "~1{id}/put",
                "~1{id}~1activate/patch", "~1{id}~1close/patch", "~1{id}/delete")) {
            assertThat(apiDocs.at(sprintPath + operation + "/description").asText()).isNotBlank();
        }
        assertThat(apiDocs.at(sprintPath + "~1{id}/get/responses/200/content/*~1*/schema/$ref").asText())
                .isEqualTo("#/components/schemas/SprintModel");
        for (String operation : List.of("/post", "~1{id}/put")) {
            assertThat(apiDocs.at(sprintPath + operation + "/requestBody/content/application~1json/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/SprintPayload");
        }
        String storyPath = "/paths/~1api~1v1~1projects~1{key}~1stories";
        for (String operation : List.of("/get", "/post", "~1{id}/get", "~1{id}/put",
                "~1{id}~1status/patch", "~1{id}~1sprint/patch", "~1{id}/delete")) {
            assertThat(apiDocs.at(storyPath + operation + "/description").asText()).isNotBlank();
        }
        assertThat(apiDocs.at(
                "/paths/~1api~1v1~1projects~1{key}~1sprints~1{sprint-id}~1stories/get/description").asText()).isNotBlank();
        assertThat(apiDocs.at(storyPath + "~1{id}/get/responses/200/content/*~1*/schema/$ref").asText())
                .isEqualTo("#/components/schemas/StoryModel");
        for (String operation : List.of("/post", "~1{id}/put")) {
            assertThat(apiDocs.at(storyPath + operation + "/requestBody/content/application~1json/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/StoryPayload");
        }
        assertThat(apiDocs.at(storyPath + "~1{id}~1status/patch/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/StoryStatusPayload");
        assertThat(apiDocs.at(storyPath + "~1{id}~1sprint/patch/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/StoryAssignmentPayload");
        assertThat(request("GET", "/swagger", null, null).statusCode()).isEqualTo(302);
    }

    @Test
    void jwtSignatureIssuerAudienceAndExpiryAreVerified() throws Exception {
        for (String invalid : List.of(
                token("https://wrong.example", "projects-api", Instant.now().plusSeconds(300)),
                token("https://test.example/issuer", "wrong-audience", Instant.now().plusSeconds(300)),
                token("https://test.example/issuer", "projects-api", Instant.now().minusSeconds(120)),
                "invalid.jwt.signature")) {
            assertThat(request("GET", "/api/v1/projects", null, invalid).statusCode()).isEqualTo(401);
        }
        assertThat(request("GET", "/api/v1/projects", null).statusCode()).isEqualTo(200);
    }

    @Test
    void projectsSharePersistenceAcrossVersionsAndSupportCrud() throws Exception {
        var created = request("POST", "/api/v1/projects/", "{\"key\":\"ABCDE\",\"displayName\":\"Demo\",\"description\":\"First\"}");
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat(created.headers().firstValue("Location")).contains("/api/v1/projects/ABCDE");
        JsonNode v1 = json.readTree(created.body());
        assertThat(v1.get("displayName").asText()).isEqualTo("Demo");
        assertThat(v1.has("name")).isFalse();
        assertThat(v1.has("createdAt")).isFalse();
        JsonNode v2 = success("GET", "/api/v2/projects/ABCDE", null, 200);
        assertThat(v2.get("name").asText()).isEqualTo("Demo");
        assertThat(Instant.parse(v2.get("createdAt").asText())).isBeforeOrEqualTo(Instant.now());
        assertThat(v2.has("displayName")).isFalse();
        success("PUT", "/api/v2/projects/ABCDE", "{\"name\":\"Updated\",\"description\":\"Second\"}", 200);
        assertThat(success("GET", "/api/v1/projects/ABCDE", null, 200).get("displayName").asText()).isEqualTo("Updated");
        assertThat(success("GET", "/api/v2/projects/", null, 200).size()).isEqualTo(1);
        assertThat(request("DELETE", "/api/v1/projects/ABCDE", null).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/v2/projects/ABCDE", null).statusCode()).isEqualTo(404);
        success("POST", "/api/v2/projects", "{\"key\":\"FGHIJ\",\"name\":\"Second\",\"description\":\"Description\"}", 201);
        success("PUT", "/api/v1/projects/FGHIJ", "{\"displayName\":\"Renamed\",\"description\":\"Description\"}", 200);
        assertThat(request("DELETE", "/api/v2/projects/FGHIJ", null).statusCode()).isEqualTo(204);
    }

    @Test
    void projectValidationAndDatabaseUniquenessAreEnforced() throws Exception {
        for (String body : List.of(
                "{\"key\":\"abcde\",\"displayName\":\"Demo\",\"description\":\"x\"}",
                "{\"key\":\"ABCDEF\",\"displayName\":\"Demo\",\"description\":\"x\"}",
                "{\"key\":\"ABCDE\",\"displayName\":\" \",\"description\":\"x\"}",
                "{\"key\":\"ABCDE\",\"displayName\":\"Demo\"}",
                json.writeValueAsString(new ProjectPayload("x".repeat(201), "x", "ABCDE")))) {
            assertThat(request("POST", "/api/v1/projects", body).statusCode()).isEqualTo(400);
        }
        project("ABCDE", "Demo");
        assertThat(request("POST", "/api/v1/projects", "{\"key\":\"FGHIJ\",\"displayName\":\"demo\",\"description\":\"x\"}")
                .statusCode()).isEqualTo(409);
        assertThat(request("POST", "/api/v2/projects", "{\"key\":\"ABCDE\",\"name\":\"Other\",\"description\":\"x\"}")
                .statusCode()).isEqualTo(409);
        project("FGHIJ", "Other");
        assertThat(request("PUT", "/api/v2/projects/FGHIJ", "{\"name\":\"DEMO\",\"description\":\"x\"}").statusCode()).isEqualTo(409);
    }

    @Test
    void sprintsEnforceDatesUniquenessProjectScopeAndRestrictedDeletes() throws Exception {
        project("ABCDE", "Demo");
        project("FGHIJ", "Other");
        assertThat(success("GET", "/api/v1/projects/ABCDE/sprints/", null, 200).size()).isZero();
        assertThat(request("POST", "/api/v1/projects/ABCDE/sprints",
                "{\"name\":\"Sprint\",\"startDate\":\"2027-01-14\",\"endDate\":\"2027-01-01\"}").statusCode()).isEqualTo(400);
        assertThat(request("POST", "/api/v1/projects/ABCDE/sprints", "{\"name\":\"Sprint\"}").statusCode()).isEqualTo(400);
        int id = sprint("ABCDE", "Sprint");
        assertThat(request("PUT", "/api/v1/projects/ABCDE/sprints/" + id,
                "{\"name\":\"Renamed\",\"startDate\":\"2027-01-14\",\"endDate\":\"2027-01-01\"}").statusCode()).isEqualTo(400);
        assertThat(success("GET", "/api/v1/projects/ABCDE/sprints/" + id, null, 200).get("name").asText()).isEqualTo("Sprint");
        assertThat(request("POST", "/api/v1/projects/ABCDE/sprints",
                "{\"name\":\"sprint\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-01\"}").statusCode()).isEqualTo(409);
        sprint("FGHIJ", "Sprint");
        assertThat(request("GET", "/api/v1/projects/FGHIJ/sprints/" + id, null).statusCode()).isEqualTo(404);
        var updated = success("PUT", "/api/v1/projects/ABCDE/sprints/" + id,
                "{\"name\":\"Renamed\",\"startDate\":\"2027-01-02\",\"endDate\":\"2027-01-02\"}", 200);
        assertThat(updated.get("state").asText()).isEqualTo("New");
        assertThat(request("DELETE", "/api/v1/projects/ABCDE", null).statusCode()).isEqualTo(409);
        assertThat(request("DELETE", "/api/v1/projects/ABCDE/sprints/" + id, null).statusCode()).isEqualTo(204);
    }

    @Test
    void storyPrefixPointsAndRequiredAssignmentAreValidated() throws Exception {
        project("ABCDE", "Demo");
        String base = "/api/v1/projects/ABCDE/stories";
        for (String body : List.of("{\"name\":\"Work\",\"description\":\"\",\"storyPoints\":4}",
                "{\"name\":\"Work\"}", json.writeValueAsString(new StoryPayload("x".repeat(194), "", 1)))) {
            assertThat(request("POST", base, body).statusCode()).isEqualTo(400);
        }
        var created = success("POST", base, json.writeValueAsString(new StoryPayload("x".repeat(193), "", null)), 201);
        assertThat(created.get("name").asText()).hasSize(200).startsWith("ABCDE: ");
        assertThat(created.get("status").asText()).isEqualTo("New");
        assertThat(created.get("sprintId").isNull()).isTrue();
        int id = created.get("id").asInt();
        var updated = success("PUT", base + "/" + id, "{\"name\":\"ABCDE: Work\",\"description\":\"Updated\",\"storyPoints\":20}", 200);
        assertThat(updated.get("name").asText()).isEqualTo("ABCDE: Work");
        assertThat(updated.get("storyPoints").asInt()).isEqualTo(20);
        assertThat(request("PATCH", base + "/" + id + "/sprint", "{}").statusCode()).isEqualTo(400);
        assertThat(request("PATCH", base + "/" + id + "/sprint", "{\"sprintId\":0}").statusCode()).isEqualTo(400);
        success("PATCH", base + "/" + id + "/sprint", "{\"sprintId\":null}", 200);
        assertThat(request("DELETE", "/api/v1/projects/ABCDE", null).statusCode()).isEqualTo(409);
        assertThat(request("DELETE", base + "/" + id, null).statusCode()).isEqualTo(204);
        assertThat(request("DELETE", base + "/" + id, null).statusCode()).isEqualTo(404);
    }

    @Test
    void assignmentsCannotCrossProjectsOrMoveWithoutUnassigning() throws Exception {
        project("ABCDE", "Demo");
        project("FGHIJ", "Other");
        int first = sprint("ABCDE", "First");
        int second = sprint("ABCDE", "Second");
        int foreign = sprint("FGHIJ", "Foreign");
        int story = story("ABCDE");
        String base = "/api/v1/projects/ABCDE/stories/" + story + "/sprint";
        assertThat(request("PATCH", base, "{\"sprintId\":" + foreign + "}").statusCode()).isEqualTo(400);
        assertThat(request("GET", "/api/v1/projects/FGHIJ/stories/" + story, null).statusCode()).isEqualTo(404);
        success("PATCH", base, "{\"sprintId\":" + first + "}", 200);
        success("PATCH", base, "{\"sprintId\":" + first + "}", 200);
        assertThat(request("PATCH", base, "{\"sprintId\":" + second + "}").statusCode()).isEqualTo(409);
        assertThat(success("GET", "/api/v1/projects/ABCDE/sprints/" + first + "/stories", null, 200).size()).isEqualTo(1);
        assertThat(request("DELETE", "/api/v1/projects/ABCDE/sprints/" + first, null).statusCode()).isEqualTo(409);
        success("PATCH", base, "{\"sprintId\":null}", 200);
        success("PATCH", base, "{\"sprintId\":" + second + "}", 200);
    }

    @Test
    void sprintLifecyclePublishesKafkaEventsAndUpdatesStories() throws Exception {
        project("ABCDE", "Demo");
        int first = sprint("ABCDE", "First");
        int second = sprint("ABCDE", "Second");
        int story = story("ABCDE");
        String sprintBase = "/api/v1/projects/ABCDE/sprints/";
        String storyBase = "/api/v1/projects/ABCDE/stories/" + story;
        success("PATCH", storyBase + "/sprint", "{\"sprintId\":" + first + "}", 200);
        assertThat(request("PATCH", sprintBase + first + "/close", null).statusCode()).isEqualTo(409);
        assertThat(success("PATCH", sprintBase + first + "/activate", null, 200).get("state").asText()).isEqualTo("Active");
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(success("GET", storyBase, null, 200).get("status").asText()).isEqualTo("Ready"));
        assertThat(request("PATCH", sprintBase + second + "/activate", null).statusCode()).isEqualTo(409);
        assertThat(request("PATCH", sprintBase + first + "/activate", null).statusCode()).isEqualTo(409);
        assertThat(request("PATCH", sprintBase + first + "/close", null).statusCode()).isEqualTo(409);
        assertThat(request("PATCH", storyBase + "/status", "{\"status\":\"Completed\"}").statusCode()).isEqualTo(409);
        for (String status : List.of("Development", "Test", "Completed")) {
            success("PATCH", storyBase + "/status", "{\"status\":\"" + status + "\"}", 200);
        }
        assertThat(success("PATCH", sprintBase + first + "/close", null, 200).get("state").asText()).isEqualTo("Closed");
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(success("GET", storyBase, null, 200).get("status").asText()).isEqualTo("Closed"));
        assertThat(request("PATCH", storyBase + "/sprint", "{\"sprintId\":null}").statusCode()).isEqualTo(409);
        int another = story("ABCDE");
        assertThat(request("PATCH", "/api/v1/projects/ABCDE/stories/" + another + "/sprint",
                "{\"sprintId\":" + first + "}").statusCode()).isEqualTo(409);
        success("PATCH", sprintBase + second + "/activate", null, 200);
    }

    @Test
    void manualStoryStatusTransitionsAreForwardOnly() throws Exception {
        project("ABCDE", "Demo");
        int story = story("ABCDE");
        String base = "/api/v1/projects/ABCDE/stories/" + story + "/status";
        for (String status : List.of("New", "Ready", "Closed", "unknown")) {
            assertThat(request("PATCH", base, "{\"status\":\"" + status + "\"}").statusCode()).isEqualTo(409);
        }
        for (String status : List.of("In preparation", "Ready", "Development", "Test", "Completed")) {
            assertThat(success("PATCH", base, "{\"status\":\"" + status + "\"}", 200).get("status").asText()).isEqualTo(status);
        }
        assertThat(request("PATCH", base, "{\"status\":\"Completed\"}").statusCode()).isEqualTo(409);
    }

    @Test
    void dotnetCompatibleKafkaEventIsConsumedAndDuplicateDeliveryIsIdempotent() throws Exception {
        project("ABCDE", "Demo");
        int sprint = sprint("ABCDE", "First");
        int story = story("ABCDE");
        int projectId = db.sql("SELECT \"Id\" FROM \"Projects\" WHERE \"Key\" = 'ABCDE'").query(Integer.class).single();
        success("PATCH", "/api/v1/projects/ABCDE/stories/" + story + "/sprint", "{\"sprintId\":" + sprint + "}", 200);
        String event = """
                {"eventId":"%s","sprintId":%d,"projectId":%d,"lastState":"New","newState":"Active",
                 "timestamp":"2026-12-29T09:00:00Z","eventType":"SprintStateChangedEvent"}
                """.formatted(UUID.randomUUID(), sprint, projectId);
        kafka.send("sprint-state-changed", Integer.toString(sprint), event).get();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(db.sql("SELECT status FROM stories WHERE id = ?").param(story).query(String.class).single()).isEqualTo("Ready"));
        kafka.send("sprint-state-changed", Integer.toString(sprint), event).get();
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(db.sql("SELECT status FROM stories WHERE id = ?").param(story).query(String.class).single()).isEqualTo("Ready"));
    }
}
