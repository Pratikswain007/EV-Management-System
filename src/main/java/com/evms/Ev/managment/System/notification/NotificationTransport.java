package com.evms.Ev.managment.System.notification;

import java.util.concurrent.TimeUnit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(name = "evms.notifications.enabled", havingValue = "true")
public class NotificationTransport {
    static final String TOPIC = "evms.notifications.v1";
    private final JdbcTemplate db;
    private final KafkaTemplate<String, String> kafka;

    @Bean
    NewTopic notificationTopic() {
        return TopicBuilder.name(TOPIC).partitions(3).build();
    }

    @Bean
    NewTopic notificationFailures() {
        return TopicBuilder.name(TOPIC + ".DLT").partitions(3).build();
    }

    @Bean
    DefaultErrorHandler notificationErrors() {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, error) -> new org.apache.kafka.common.TopicPartition(TOPIC + ".DLT", record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(2000, 3));
    }

    private record Event(long id, String key) {}

    // Reserve each event with a conditional update. The consumer closes the retry window.
    @Scheduled(fixedDelayString = "${evms.notifications.poll-ms:1000}", scheduler = "notificationScheduler")
    public void publish() {
        var due = db.query("""
                SELECT event_id,reference_type,reference_id FROM notification_outbox
                WHERE next_attempt <= UTC_TIMESTAMP(6) ORDER BY next_attempt,event_id LIMIT 100
                """, (rs,i) -> new Event(rs.getLong(1), rs.getString(2) + ":" + rs.getLong(3)));
        for (var event : due) {
            if (db.update("""
                    UPDATE notification_outbox SET
                    next_attempt=IF(attempts>=9,NULL,TIMESTAMPADD(SECOND,LEAST(1800,60 << attempts),UTC_TIMESTAMP(6))),
                    attempts=attempts+1 WHERE event_id=? AND next_attempt <= UTC_TIMESTAMP(6)
                    """, event.id()) == 0) continue;
            try {
                kafka.send(TOPIC, event.key(), Long.toString(event.id())).get(15, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception failure) {
                log.warn("Kafka publication failed for event {}", event.id(), failure);
                return;
            }
        }
    }

    @Bean
    ThreadPoolTaskScheduler notificationScheduler() {
        return new ThreadPoolTaskScheduler();
    }

    // Keep payment reconciliation on a separate scheduler during broker outages.
    @Bean
    ThreadPoolTaskScheduler taskScheduler() {
        return new ThreadPoolTaskScheduler();
    }

    @Transactional
    @KafkaListener(topics = TOPIC, groupId = "${evms.notifications.group:evms-inbox-v1}",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
    public void deliver(String value) {
        long id = Long.parseLong(value);
        if (db.update("""
                UPDATE notification_outbox SET delivered_at=UTC_TIMESTAMP(6),next_attempt=NULL
                WHERE event_id=? AND delivered_at IS NULL AND attempts>0
                """, id) == 1) {
            db.update("""
                    INSERT INTO notifications(event_id,recipient)
                    SELECT event_id,recipient FROM notification_outbox WHERE event_id=?
                    """, id);
        }
    }
}
