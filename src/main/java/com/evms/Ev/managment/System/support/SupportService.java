package com.evms.Ev.managment.System.support;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class SupportService {
    private final JdbcTemplate db;
    private final NotificationEvents events;
    private final ResponseDeadlines deadlines;

    public record Create(Long requestId, Long invoiceId, String category, String subject, String description) {}
    public record Message(String body) {}
    public record Decision(String reason) {}
    public record Assignment(Long adminId) {}
    public record Priority(String value) {}
    public record Ticket(long id, long customerId, Long companyId, Long requestId, Long invoiceId,
            String category, String subject, String description, String priority, String status,
            Long assignedAdminId, long version, LocalDateTime createdAt, LocalDateTime firstResponseDueAt,
            LocalDateTime firstRespondedAt, LocalDateTime remindedAt, LocalDateTime breachedAt) {}
    public record Entry(long id, String authorType, String visibility, String body, LocalDateTime createdAt) {}
    public record History(long id, String actorType, String action, String previousStatus,
            String newStatus, String reason, LocalDateTime createdAt) {}

    private long account(Jwt jwt) { return jwt.<Number>getClaim("accountId").longValue(); }
    private String role(Jwt jwt) { return jwt.getClaimAsString("accountType"); }
    private ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
    private void text(String value, int limit, String field) {
        if (value == null || value.isBlank() || value.length() > limit) throw invalid("Invalid " + field);
    }
    private String category(String value) {
        if (value == null) throw invalid("Missing category");
        return switch (value) {
            case "INSTALLATION","TECHNICIAN","SCHEDULING","QUOTATION","TECHNICAL",
                 "PAYMENT","REFUND","COMPANY_COMPLAINT","GENERAL" -> value;
            default -> throw invalid("Invalid category");
        };
    }
    private Ticket map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Ticket(rs.getLong("ticket_id"),rs.getLong("customer_id"),
                (Long)rs.getObject("company_id"),(Long)rs.getObject("request_id"),
                (Long)rs.getObject("invoice_id"),rs.getString("category"),rs.getString("subject"),
                rs.getString("description"),rs.getString("priority"),rs.getString("status"),
                (Long)rs.getObject("assigned_admin_id"),rs.getLong("version"),
                rs.getObject("created_at_utc",LocalDateTime.class),
                rs.getObject("first_response_due_at",LocalDateTime.class),
                rs.getObject("first_responded_at",LocalDateTime.class),
                rs.getObject("reminded_at",LocalDateTime.class),
                rs.getObject("breached_at",LocalDateTime.class));
    }
    private Ticket find(long id) {
        return db.query("SELECT * FROM support_tickets WHERE ticket_id=?",this::map,id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private boolean confidential(Ticket t) {
        return List.of("PAYMENT","REFUND","COMPANY_COMPLAINT").contains(t.category());
    }
    private Ticket accessible(Jwt jwt, long id) {
        Ticket t=find(id);
        boolean allowed=switch (role(jwt)) {
            case "ADMIN" -> true;
            case "CUSTOMER" -> t.customerId()==account(jwt);
            case "EV_COMPANY" -> !confidential(t) && t.companyId()!=null && t.companyId()==account(jwt);
            default -> false;
        };
        if (!allowed) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return t;
    }
    public Ticket get(Jwt jwt,long id) { return accessible(jwt,id); }
    public List<Ticket> list(Jwt jwt,int page,int size,String status) {
        if (page<0 || size<1 || size>100 || (status!=null && !List.of("OPEN","ASSIGNED","IN_PROGRESS",
                "WAITING_FOR_CUSTOMER","ESCALATED","RESOLVED","CLOSED","REOPENED").contains(status)))
            throw invalid("Invalid filter");
        String scope=switch (role(jwt)) {
            case "CUSTOMER" -> "customer_id=?";
            case "EV_COMPANY" -> "company_id=? AND category NOT IN ('PAYMENT','REFUND','COMPANY_COMPLAINT')";
            case "ADMIN" -> "1=?"; default -> throw invalid("Invalid role");
        };
        return db.query("SELECT * FROM support_tickets WHERE "+scope+" AND (? IS NULL OR status=?)"
                +" ORDER BY ticket_id DESC LIMIT ? OFFSET ?",this::map,
                role(jwt).equals("ADMIN")?1:account(jwt),status,status,size,(long)page*size);
    }
    @Transactional
    public Ticket create(Jwt jwt,Create input,String key) {
        text(key,128,"idempotency key");
        if (!key.chars().allMatch(c -> c>=33 && c<=126)) throw invalid("Invalid idempotency key");
        text(input.subject(),160,"subject");
        text(input.description(),3000,"description");
        String cat=category(input.category());
        long customer=account(jwt);
        var existing=db.query("SELECT * FROM support_tickets WHERE customer_id=? AND idempotency_key=?",
                this::map,customer,key);
        if (!existing.isEmpty()) {
            Ticket t=existing.getFirst();
            if (!same(t,input,cat)) throw conflict("Idempotency key already used");
            return t;
        }
        Long company=null;
        if (input.requestId()!=null) {
            var owners=db.query("SELECT company_id FROM installation_requests WHERE request_id=? AND customer_id=?",
                    (rs,n)->rs.getLong(1),input.requestId(),customer);
            if (owners.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            company=owners.getFirst();
        }
        if (input.invoiceId()!=null) {
            var invoices=db.query("SELECT company_id,request_id FROM invoices WHERE invoice_id=? AND customer_id=?"
                    +" AND issue_date IS NOT NULL",(rs,n)->new long[]{rs.getLong(1),rs.getLong(2)},
                    input.invoiceId(),customer);
            if (invoices.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            long[] invoice=invoices.getFirst();
            if (input.requestId()!=null && input.requestId()!=invoice[1]) throw invalid("Invoice and request differ");
            if (company!=null && company!=invoice[0]) throw invalid("Invoice and company differ");
            company=invoice[0];
        }
        if (company==null && !List.of("GENERAL","PAYMENT","REFUND","COMPANY_COMPLAINT").contains(cat))
            throw invalid("Installation reference required");
        if (List.of("PAYMENT","REFUND").contains(cat) && input.invoiceId()==null)
            throw invalid("Invoice reference required");
        if (cat.equals("COMPANY_COMPLAINT") && company==null) throw invalid("Company reference required");
        if (company!=null && !List.of("PAYMENT","REFUND","COMPANY_COMPLAINT").contains(cat)) {
            Integer verified=db.queryForObject("SELECT COUNT(*) FROM ev_companies WHERE company_id=?"
                    +" AND verification_status='VERIFIED'",Integer.class,company);
            if (verified==null || verified==0) throw conflict("Company unavailable for support");
        }
        var holder=new org.springframework.jdbc.support.GeneratedKeyHolder();
        try {
            Long assignedCompany=company;
            db.update(con -> {
                var statement=con.prepareStatement("""
                        INSERT INTO support_tickets(customer_id,company_id,request_id,invoice_id,category,
                          subject,description,idempotency_key) VALUES (?,?,?,?,?,?,?,?)
                        """,java.sql.Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1,customer);
                if (assignedCompany==null) statement.setNull(2,java.sql.Types.BIGINT);
                else statement.setLong(2,assignedCompany);
                if(input.requestId()==null) statement.setNull(3,java.sql.Types.BIGINT);
                else statement.setLong(3,input.requestId());
                if(input.invoiceId()==null) statement.setNull(4,java.sql.Types.BIGINT);
                else statement.setLong(4,input.invoiceId());
                statement.setString(5,cat); statement.setString(6,input.subject().trim());
                statement.setString(7,input.description().trim()); statement.setString(8,key);
                return statement;
            },holder);
        } catch (DuplicateKeyException duplicate) {
            Ticket t=db.query("SELECT * FROM support_tickets WHERE customer_id=? AND idempotency_key=?",
                    this::map,customer,key).stream().findFirst().orElseThrow(()->conflict("Retry request"));
            if (!same(t,input,cat)) throw conflict("Idempotency key already used");
            return t;
        }
        long id=holder.getKey().longValue();
        deadlines.schedule(id,"MEDIUM");
        history(id,jwt,"CREATED",null,"OPEN",null);
        if(company!=null && !confidential(find(id))) events.record("EV_COMPANY:"+company,"TICKET_CREATED","TICKET",id);
        else notifyAdmins("TICKET_CREATED",id);
        return find(id);
    }
    private boolean same(Ticket t,Create input,String category) {
        return t.category().equals(category) && t.subject().equals(input.subject().trim())
                && t.description().equals(input.description().trim())
                && java.util.Objects.equals(t.requestId(),input.requestId())
                && java.util.Objects.equals(t.invoiceId(),input.invoiceId());
    }
    private void notifyAdmins(String type,long id) {
        db.query("SELECT admin_id FROM admins WHERE status='ACTIVE'",rs -> {
            events.record("ADMIN:"+rs.getLong(1),type,"TICKET",id);
        });
    }
    private void history(long id,Jwt jwt,String action,String previous,String next,String reason) {
        db.update("INSERT INTO support_ticket_history(ticket_id,actor_type,actor_id,action,previous_status,new_status,reason)"
                +" VALUES(?,?,?,?,?,?,?)",id,role(jwt),account(jwt),action,previous,next,reason);
    }
    private void notifyOther(Jwt jwt,Ticket t,String type) {
        if (!role(jwt).equals("CUSTOMER"))
            events.record("CUSTOMER:"+t.customerId(),type,"TICKET",t.id());
        if (!role(jwt).equals("EV_COMPANY") && !confidential(t) && t.companyId()!=null)
            events.record("EV_COMPANY:"+t.companyId(),type,"TICKET",t.id());
    }
    @Transactional
    public Ticket transition(Jwt jwt,long id,String action,String reason) {
        Ticket t=accessible(jwt,id);
        if (List.of("ESCALATE","RESOLVE","REOPEN").contains(action)) text(reason,500,"reason");
        String old=t.status();
        String next=switch (action) {
            case "ESCALATE" -> {
                if(!List.of("OPEN","ASSIGNED","IN_PROGRESS","WAITING_FOR_CUSTOMER","REOPENED").contains(old))
                    throw conflict("Ticket cannot be escalated");
                yield "ESCALATED";
            }
            case "RESOLVE" -> {
                if(role(jwt).equals("CUSTOMER") || List.of("RESOLVED","CLOSED").contains(old))
                    throw conflict("Ticket cannot be resolved");
                yield "RESOLVED";
            }
            case "CONFIRM" -> {
                if(!role(jwt).equals("CUSTOMER") || !old.equals("RESOLVED"))
                    throw conflict("Ticket cannot be confirmed");
                yield "CLOSED";
            }
            case "REOPEN" -> {
                if(role(jwt).equals("EV_COMPANY") || !List.of("CLOSED","RESOLVED").contains(old))
                    throw conflict("Ticket cannot be reopened");
                yield "REOPENED";
            }
            default -> throw invalid("Invalid action");
        };
        if (db.update("""
                UPDATE support_tickets SET status=?,version=version+1,updated_at_utc=UTC_TIMESTAMP(6),
                resolved_at_utc=CASE WHEN ?='RESOLVED' THEN UTC_TIMESTAMP(6) ELSE resolved_at_utc END,
                closed_at_utc=CASE WHEN ?='CLOSED' THEN UTC_TIMESTAMP(6) ELSE closed_at_utc END
                WHERE ticket_id=? AND version=?
                """,next,next,next,id,t.version())!=1) throw conflict("Ticket was updated");
        if (next.equals("RESOLVED")) deadlines.respond(id);
        history(id,jwt,action,old,next,reason);
        notifyOther(jwt,t,"TICKET_"+next);
        if(next.equals("ESCALATED")) notifyAdmins("TICKET_ESCALATED",id);
        return find(id);
    }
    @Transactional
    public Ticket assign(Jwt jwt,long id,long admin) {
        Ticket t=accessible(jwt,id);
        if(!role(jwt).equals("ADMIN")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        Integer active=db.queryForObject("SELECT COUNT(*) FROM admins WHERE admin_id=? AND status='ACTIVE'",
                Integer.class,admin);
        if(active==null || active==0) throw invalid("Unknown active admin");
        String next=t.status().equals("OPEN")?"ASSIGNED":t.status();
        if(db.update("UPDATE support_tickets SET assigned_admin_id=?,status=?,version=version+1,"
                +"updated_at_utc=UTC_TIMESTAMP(6) WHERE ticket_id=? AND version=?",
                admin,next,id,t.version())!=1) throw conflict("Ticket was updated");
        db.update("INSERT INTO support_ticket_assignments(ticket_id,assigned_admin_id,actor_type,actor_id)"
                +" VALUES(?,?,'ADMIN',?)",id,admin,account(jwt));
        history(id,jwt,"ASSIGNED",t.status(),next,null);
        events.record("ADMIN:"+admin,"TICKET_ASSIGNED","TICKET",id);
        return find(id);
    }
    @Transactional
    public Ticket priority(Jwt jwt,long id,String priority) {
        Ticket t=accessible(jwt,id);
        if(!role(jwt).equals("ADMIN")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if(priority==null || !List.of("LOW","MEDIUM","HIGH","CRITICAL").contains(priority)) throw invalid("Invalid priority");
        if (t.priority().equals(priority)) return t;
        if(db.update("UPDATE support_tickets SET priority=?,version=version+1,updated_at_utc=UTC_TIMESTAMP(6)"
                +" WHERE ticket_id=? AND version=?",priority,id,t.version())!=1) throw conflict("Ticket was updated");
        deadlines.schedule(id,priority);
        history(id,jwt,"PRIORITY_CHANGED",t.status(),t.status(),priority);
        return find(id);
    }
    @Transactional
    public Entry message(Jwt jwt,long id,String body,boolean internal) {
        db.queryForList("SELECT ticket_id FROM support_tickets WHERE ticket_id=? FOR UPDATE",Long.class,id);
        Ticket t=accessible(jwt,id);
        text(body,3000,"message");
        if(List.of("CLOSED","RESOLVED").contains(t.status())) throw conflict("Ticket is closed for replies");
        if(internal && role(jwt).equals("CUSTOMER")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String visibility=internal ? (role(jwt).equals("ADMIN")?"ADMIN":"COMPANY_ADMIN") : "PUBLIC";
        var holder=new org.springframework.jdbc.support.GeneratedKeyHolder();
        db.update(con -> {
            var statement=con.prepareStatement("INSERT INTO support_ticket_messages(ticket_id,author_type,"
                    +"author_id,visibility,body) VALUES(?,?,?,?,?)",java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1,id);statement.setString(2,role(jwt));statement.setLong(3,account(jwt));
            statement.setString(4,visibility);statement.setString(5,body.trim());
            return statement;
        },holder);
        if(!internal && !role(jwt).equals("CUSTOMER")) deadlines.respond(id);
        if(!internal) notifyOther(jwt,t,"TICKET_REPLIED");
        else if(role(jwt).equals("EV_COMPANY")) notifyAdmins("TICKET_INTERNAL_NOTE",id);
        return db.query("SELECT * FROM support_ticket_messages WHERE message_id=?",
                (rs,n)->new Entry(rs.getLong(1),rs.getString("author_type"),rs.getString("visibility"),
                rs.getString("body"),rs.getObject("created_at_utc",LocalDateTime.class)),holder.getKey().longValue()).getFirst();
    }
    public List<Entry> messages(Jwt jwt,long id,int page,int size) {
        accessible(jwt,id);
        if(page<0 || size<1 || size>100) throw invalid("Invalid page");
        String scope=switch (role(jwt)) {
            case "CUSTOMER" -> "AND visibility='PUBLIC'";
            case "EV_COMPANY" -> "AND visibility IN ('PUBLIC','COMPANY_ADMIN')";
            case "ADMIN" -> "";
            default -> throw invalid("Invalid role");
        };
        return db.query("SELECT * FROM support_ticket_messages WHERE ticket_id=? "+scope
                +" ORDER BY message_id LIMIT ? OFFSET ?",(rs,n)->new Entry(rs.getLong(1),
                rs.getString("author_type"),rs.getString("visibility"),rs.getString("body"),
                rs.getObject("created_at_utc",LocalDateTime.class)),id,size,(long)page*size);
    }
    public List<History> history(Jwt jwt,long id,int page,int size) {
        accessible(jwt,id);
        if(page<0 || size<1 || size>100) throw invalid("Invalid page");
        return db.query("SELECT entry_id,actor_type,action,previous_status,new_status,reason,created_at_utc"
                +" FROM support_ticket_history WHERE ticket_id=? ORDER BY entry_id LIMIT ? OFFSET ?",
                (rs,n)->new History(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getObject(7,LocalDateTime.class)),
                id,size,(long)page*size);
    }
}
