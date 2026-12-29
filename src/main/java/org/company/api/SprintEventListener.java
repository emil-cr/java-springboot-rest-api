package org.company.api;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SprintEventListener {
    private static final Logger LOG = LoggerFactory.getLogger(SprintEventListener.class);
    private final JdbcClient db;
    private final JsonMapper json;

    public SprintEventListener(JdbcClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @KafkaListener(topics = "${app.kafka.topic:sprint-state-changed}",
            groupId = "${spring.kafka.consumer.group-id:sprint-state-changed-stories}")
    @Transactional
    public void receive(String payload) {
        var event = json.readValue(payload, SprintMessaging.StateChanged.class);
        boolean activate = "New".equals(event.lastState()) && "Active".equals(event.newState());
        boolean close = "Active".equals(event.lastState()) && "Closed".equals(event.newState());
        if (event.eventId() == null || new UUID(0, 0).equals(event.eventId()) || event.projectId() <= 0
                || event.sprintId() <= 0 || event.timestamp() == null || (!activate && !close)) {
            throw new IllegalArgumentException("Invalid SprintStateChangedEvent");
        }
        int updated = db.sql("""
                UPDATE stories SET status = ? WHERE project_id = ? AND sprint_id = ? AND status <> ?
                """).params(activate ? "Ready" : "Closed", event.projectId(), event.sprintId(),
                        activate ? "Ready" : "Closed").update();
        LOG.info("Processed sprint {} event; updated {} stories", event.sprintId(), updated);
    }
}
