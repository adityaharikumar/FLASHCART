package com.flashcart.webhook.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class WebhookRepository {
    private final JdbcTemplate db;

    public Boolean processed(String eventId) {
        return db.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM webhook_events WHERE event_id=?)",Boolean.class,eventId);
    }

    public int claim(String eventId, String event, String ref) {
        return db.update("""
                INSERT INTO webhook_events(event_id,event_type,payment_ref,result)
                VALUES (?,?,?,'PROCESSING') ON CONFLICT DO NOTHING
                """,eventId,event,ref);
    }

    public int complete(String result, String eventId) {
        return db.update("UPDATE webhook_events SET result=? WHERE event_id=?",result,eventId);
    }
}