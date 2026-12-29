package com.evms.Ev.managment.System.notification;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name="evms.messaging.enabled",havingValue="true")
class WarrantyDelivery {
    private final JdbcClient db;
    private final ObjectMapper json;
    private final URI endpoint;
    private final String token;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    WarrantyDelivery(JdbcClient db,ObjectMapper json,@Value("${EVMS_MESSAGING_URL}") URI endpoint,
                     @Value("${EVMS_MESSAGING_TOKEN}") String token) {
        if (!"https".equals(endpoint.getScheme()) || endpoint.getHost()==null || endpoint.getUserInfo()!=null
                || token.isBlank()) throw new IllegalStateException("Configure an HTTPS messaging relay and token");
        this.db=db;
        this.json=json;
        this.endpoint=endpoint;
        this.token=token;
    }

    record Job(long eventId,String channel,int attempts) {}
    record Message(String destination,String eventType,String referenceType,long referenceId) {
        String body() {
            String title=switch(eventType) {
                case "INSPECTION_REMINDER" -> "Your inspection is scheduled within 24 hours";
                case "SERVICE_REMINDER" -> "Your service visit is scheduled within 24 hours";
                case "CLAIM_RESOLVED" -> "Your claim has been resolved. Please rate your service";
                case "WARRANTY_PAYMENT_PENDING" -> "Your warranty payment is due";
                case "WARRANTY_EXPIRED" -> "Your coverage has expired. Check renewal eligibility";
                default -> eventType.replace('_',' ').toLowerCase(Locale.ROOT);
            };
            return "EVMS "+referenceType.toLowerCase(Locale.ROOT).replace('_',' ')+" #"+referenceId+
                    ". "+title+". Sign in for the latest details.";
        }
    }

    @Bean
    static ThreadPoolTaskScheduler messagingScheduler() {
        return new ThreadPoolTaskScheduler();
    }

    @Bean
    @ConditionalOnProperty(name="evms.notifications.enabled",havingValue="false",matchIfMissing=true)
    static ThreadPoolTaskScheduler taskScheduler() {
        return new ThreadPoolTaskScheduler();
    }

    @Scheduled(fixedDelay=3000,scheduler="messagingScheduler")
    void dispatch() {
        var jobs=db.sql("""
                SELECT event_id,channel,attempts FROM warranty_delivery
                WHERE state='PENDING' AND next_attempt<=UTC_TIMESTAMP(6) ORDER BY next_attempt LIMIT 10
                """).query(Job.class).list();
        for (Job job:jobs) {
            if (Thread.currentThread().isInterrupted()) return;
            if (db.sql("""
                    UPDATE warranty_delivery SET attempts=attempts+1,next_attempt=UTC_TIMESTAMP(6)+INTERVAL 1 MINUTE
                    WHERE event_id=? AND channel=? AND state='PENDING' AND attempts=? AND next_attempt<=UTC_TIMESTAMP(6)
                    """).params(job.eventId,job.channel,job.attempts).update()!=1) continue;
            var message=db.sql("""
                    SELECT IF(d.channel='EMAIL',c.email,c.phone_number) AS destination,o.event_type,o.reference_type,o.reference_id
                    FROM warranty_delivery d JOIN notification_outbox o USING(event_id)
                    JOIN customers c ON o.recipient=CONCAT('CUSTOMER:',c.customer_id)
                    JOIN warranty_preferences p ON p.customer_id=c.customer_id
                    WHERE d.event_id=? AND d.channel=? AND d.state='PENDING' AND c.status='ACTIVE'
                    AND IF(d.channel='EMAIL',p.email_enabled AND c.email_verified,p.sms_enabled AND c.phone_verified)
                    AND o.occurred_at>UTC_TIMESTAMP(6)-INTERVAL 24 HOUR
                    AND (o.event_type NOT IN ('SERVICE_REMINDER','INSPECTION_REMINDER') OR EXISTS(
                        SELECT 1 FROM warranty_reminders r
                        WHERE r.source_type=o.reference_type AND r.source_id=o.reference_id
                        AND r.appointment>UTC_TIMESTAMP(6) AND (
                            (r.source_type='WARRANTY_REQUEST' AND EXISTS(
                                SELECT 1 FROM warranty_requests w WHERE w.id=r.source_id
                                AND w.status='INSPECTION_SCHEDULED' AND w.scheduled_at=r.appointment))
                            OR (r.source_type='WARRANTY_CLAIM' AND EXISTS(
                                SELECT 1 FROM warranty_claims k WHERE k.id=r.source_id
                                AND k.status=IF(o.event_type='SERVICE_REMINDER','SERVICE_SCHEDULED','INSPECTION_SCHEDULED'))))))
                    """).params(job.eventId,job.channel).query(Message.class).optional();
            String state=message.isEmpty()?"SKIPPED":send(job,message.get())?"ACCEPTED":
                    job.attempts>=4?"FAILED":"PENDING";
            db.sql("""
                    UPDATE warranty_delivery SET state=?,next_attempt=TIMESTAMPADD(MINUTE,1 << LEAST(attempts,8),UTC_TIMESTAMP(6))
                    WHERE event_id=? AND channel=? AND attempts=? AND state='PENDING'
                    """).params(state,job.eventId,job.channel,job.attempts+1).update();
        }
    }

    private boolean send(Job job,Message message) {
        try {
            var payload=Map.of("channel",job.channel,"to",message.destination,
                    "subject","EVMS warranty update","body",message.body());
            var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(5))
                    .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                    .header("Idempotency-Key","evms-"+job.eventId+"-"+job.channel)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
            int status=http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
            return status>=200 && status<300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException e) {
            return false;
        }
        return false;
    }
}
