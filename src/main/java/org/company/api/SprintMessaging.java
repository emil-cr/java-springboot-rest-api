package org.company.api;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SprintMessaging {
    public record StateChanged(UUID eventId, int sprintId, int projectId, String lastState,
                               String newState, Instant timestamp, String eventType) {}
    private static final Logger LOG = LoggerFactory.getLogger(SprintMessaging.class);
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String topic;

    public SprintMessaging(KafkaTemplate<String, String> kafka, JsonMapper json,
                           @Value("${app.kafka.topic:sprint-state-changed}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    public void publish(int sprintId, int projectId, String lastState, String newState) {
        var event = new StateChanged(UUID.randomUUID(), sprintId, projectId, lastState, newState,
                Instant.now(), "SprintStateChangedEvent");
        String payload = json.writeValueAsString(event);
        try {
            kafka.send(topic, Integer.toString(sprintId), payload).get(15, TimeUnit.SECONDS);
            LOG.info("Published {} for sprint {}", event.eventType(), sprintId);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOG.error("Sprint publication interrupted", exception);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Sprint event publication was interrupted.");
        } catch (ExecutionException | TimeoutException | org.springframework.kafka.KafkaException exception) {
            LOG.error("Sprint event publication failed", exception);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Sprint event publication failed.");
        }
    }
}
