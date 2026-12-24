package com.evms.Ev.managment.System.notification;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final JdbcTemplate db;

    public record Notice(long id, String type, String referenceType, long referenceId,
                         Instant createdAt, boolean read) {
        public String getTitle() {
            return type.charAt(0) + type.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
        }

        public String getMessage() {
            return getTitle() + ". Open " + referenceType.toLowerCase(Locale.ROOT)
                    + " #" + referenceId + " for the latest details.";
        }
    }

    private List<Notice> find(Jwt jwt, long id, boolean unread, String type, int size, long offset) {
        return db.query("""
                SELECT n.event_id,o.event_type,o.reference_type,o.reference_id,o.occurred_at,n.read_at
                FROM notifications n JOIN notification_outbox o USING(event_id)
                WHERE n.recipient=? AND (?=0 OR n.event_id=?) AND (?=0 OR n.read_at IS NULL)
                AND (? IS NULL OR o.event_type=?) ORDER BY n.event_id DESC LIMIT ? OFFSET ?
                """, (rs,i) -> new Notice(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4),
                rs.getObject(5, java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getObject(6)!=null),
                jwt.getSubject(), id, id, unread, type, type, size, offset);
    }

    @GetMapping
    public List<Notice> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size, @RequestParam(defaultValue="false") boolean unreadOnly,
            @RequestParam(required=false) String type) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return find(jwt, 0, unreadOnly, type, size, (long) page * size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> count(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("count", db.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient=? AND read_at IS NULL",
                Long.class, jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public Notice get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return find(jwt, id, false, null, 1, 0).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        get(jwt, id);
        db.update("UPDATE notifications SET read_at=UTC_TIMESTAMP(6) WHERE recipient=? AND event_id=? AND read_at IS NULL",
                jwt.getSubject(), id);
    }

    @PatchMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@AuthenticationPrincipal Jwt jwt) {
        db.update("UPDATE notifications SET read_at=UTC_TIMESTAMP(6) WHERE recipient=? AND read_at IS NULL",
                jwt.getSubject());
    }
}
