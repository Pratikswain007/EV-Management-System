package com.evms.Ev.managment.System.support;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class SupportMetrics {
    private final JdbcTemplate db;
    private static final String OVERDUE = "first_responded_at IS NULL AND first_response_due_at<=UTC_TIMESTAMP(6)"
            + " AND status NOT IN ('CLOSED','RESOLVED')";
    private static final String COMPANY = "company_id=? AND category NOT IN ('PAYMENT','REFUND','COMPANY_COMPLAINT')";

    public record Summary(long total, long responded, long onTime, long breached, long overdue,
                          BigDecimal averageFirstResponseMinutes) {}
    public record DueTicket(long ticketId, String priority, String status, LocalDateTime firstResponseDueAt,
                            long overdueMinutes) {}

    @GetMapping({"/api/admins/tickets/metrics","/api/companies/tickets/metrics"})
    public Summary metrics(@AuthenticationPrincipal Jwt jwt) {
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("accountType"));
        return db.queryForObject("""
                SELECT COUNT(*),COUNT(first_responded_at),
                    COUNT(CASE WHEN first_responded_at<=first_response_due_at THEN 1 END),
                    COUNT(CASE WHEN breached_at IS NOT NULL OR (%s) THEN 1 END),
                    COUNT(CASE WHEN %s THEN 1 END),
                    ROUND(AVG(TIMESTAMPDIFF(MICROSECOND,created_at_utc,first_responded_at))/60000000,2)
                FROM support_tickets WHERE %s
                """.formatted(OVERDUE,OVERDUE,admin ? "1=?" : COMPANY),
                (rs,n) -> new Summary(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),
                        rs.getLong(5),rs.getBigDecimal(6)),admin ? 1 : jwt.<Number>getClaim("accountId").longValue());
    }

    @GetMapping({"/api/admins/tickets/overdue","/api/companies/tickets/overdue"})
    public List<DueTicket> overdue(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page,
                                   @RequestParam(defaultValue="20") int size) {
        if (page<0 || size<1 || size>100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("accountType"));
        return db.query("""
                SELECT ticket_id,priority,status,first_response_due_at,
                    TIMESTAMPDIFF(MINUTE,first_response_due_at,UTC_TIMESTAMP(6))
                FROM support_tickets WHERE %s AND %s ORDER BY first_response_due_at,ticket_id LIMIT ? OFFSET ?
                """.formatted(OVERDUE,admin ? "1=?" : COMPANY),
                (rs,n) -> new DueTicket(rs.getLong(1),rs.getString(2),rs.getString(3),
                        rs.getObject(4,LocalDateTime.class),rs.getLong(5)),
                admin ? 1 : jwt.<Number>getClaim("accountId").longValue(),size,(long)page*size);
    }
}
