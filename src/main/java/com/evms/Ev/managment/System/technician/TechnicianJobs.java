package com.evms.Ev.managment.System.technician;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationAccess;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.evms.Ev.managment.System.technician.TechnicianAccounts.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation=Isolation.READ_COMMITTED)
public class TechnicianJobs {
    private final JdbcClient db;
    private final NotificationEvents events;
    private final CompanyInstallationAccess access;
    @Value("${EVMS_JOB_ACCEPT_MINUTES:30}") private int minutes;

    record Job(long id,long companyId,long technicianId,String kind,long sourceId,LocalDateTime startsAt,
               LocalDateTime endsAt,LocalDateTime deadline,String status,long version) {}
    record Decision(@NotNull @PositiveOrZero Long version,@Size(max=500) String reason) {}
    record Survey(@Positive long technicianId,@NotNull LocalDateTime startsAt,@NotNull LocalDateTime endsAt) {}

    Job survey(Jwt jwt,long requestId,Survey survey) {
        long company=account(jwt);
        var request=access.lockAssignedRequest(company,requestId);
        check(request.getStatus()==InstallationStatus.ACCEPTED);
        requirePortal(company,survey.technicianId);
        offer(company,survey.technicianId,"SURVEY",requestId,survey.startsAt,survey.endsAt);
        return current("SURVEY",requestId).orElseThrow(TechnicianAccounts::missing);
    }

    Job surveyAction(Jwt jwt,long id,String action,Decision input) {
        access.lockVerifiedCompany(account(jwt));
        Job j=load(id);
        if (!j.kind.equals("SURVEY") || j.companyId!=account(jwt)) throw missing();
        check(j.version==input.version);
        if (action.equals("start")) {
            check(Set.of("ACCEPTED","ON_THE_WAY","CHECKED_IN").contains(j.status));
            start(j.kind,j.sourceId);
            return load(id);
        }
        if (action.equals("complete")) check(j.status.equals("IN_PROGRESS"));
        else check(Set.of("OFFERED","ACCEPTED","ON_THE_WAY","CHECKED_IN").contains(j.status));
        check(input.reason!=null && !input.reason.isBlank());
        return transition(j,jwt.getSubject(),action.equals("complete")?"COMPLETED":"CANCELLED",input.reason);
    }

    public void requirePortal(long company,long technician) {
        db.sql("SELECT technician_id FROM active_technician_accounts WHERE technician_id=? AND company_id=?")
                .params(technician,company).query(Long.class).optional().orElseThrow(TechnicianAccounts::missing);
    }

    private static final String AVAILABLE="""
            SELECT t.technician_id,t.display_name FROM installation_technicians t
            JOIN technician_accounts a USING(technician_id)
            WHERE t.company_id=:company AND t.active=1 AND a.activated_at IS NOT NULL AND a.availability='AVAILABLE'
              AND (NOT EXISTS(SELECT 1 FROM technician_shifts s WHERE s.technician_id=t.technician_id)
                OR EXISTS(SELECT 1 FROM technician_shifts s WHERE s.technician_id=t.technician_id
                    AND s.starts_at<=:start AND s.ends_at>=:end))
              AND NOT EXISTS(SELECT 1 FROM technician_jobs j WHERE j.technician_id=t.technician_id
                    AND j.current_source IS NOT NULL AND j.starts_at<:end AND j.ends_at>:start)
              AND NOT EXISTS(SELECT 1 FROM installation_requests i WHERE i.technician_id=t.technician_id
                    AND i.completed_at_utc IS NULL AND i.starts_at_utc<:end AND i.ends_at_utc>:start
                    AND i.request_id<>:installation)
              AND NOT EXISTS(SELECT 1 FROM warranty_claim_history h JOIN warranty_claims c ON c.id=h.claim_id
                    WHERE h.technician_id=t.technician_id AND c.status IN ('SERVICE_SCHEDULED','IN_SERVICE')
                    AND h.scheduled_at<:end AND h.service_ends_at>:start AND c.id<>:claim
                    AND h.version=(SELECT MAX(x.version) FROM warranty_claim_history x
                        WHERE x.claim_id=c.id AND x.action_name='schedule-service'))
            """;

    JdbcClient.StatementSpec calendar(long company,LocalDateTime start,LocalDateTime end,long installation,
                                       long claim,String filter) {
        check(start.isBefore(end));
        return db.sql(AVAILABLE+filter).param("company",company).param("start",start).param("end",end)
                .param("installation",installation).param("claim",claim);
    }

    private Optional<Job> current(String kind,long source) {
        return db.sql("SELECT * FROM technician_jobs WHERE kind=? AND current_source=? FOR UPDATE")
                .params(kind,source).query(Job.class).optional();
    }

    public void offer(long company,long technician,String kind,long source,LocalDateTime start,LocalDateTime end) {
        access.lockVerifiedCompany(company);
        var previous=current(kind,source);
        if (previous.isPresent()) {
            Job old=previous.get();
            if (old.technicianId==technician && old.startsAt.equals(start) && old.endsAt.equals(end)) return;
            check(!old.status.equals("IN_PROGRESS"));
            transition(old,"EV_COMPANY:"+company,"CANCELLED","Assignment changed");
        }
        // Existing roster-only technicians continue through the company-managed workflow.
        if (db.sql("SELECT technician_id FROM technician_accounts WHERE technician_id=? AND activated_at IS NOT NULL FOR UPDATE")
                .param(technician).query(Long.class).optional().isEmpty()) {
            check(kind.equals("INSTALLATION") || kind.equals("REPAIR"));
            return;
        }
        check(minutes>0 && start.isAfter(now()) && !end.isAfter(start.plusDays(1)));
        check(!calendar(company,start,end,kind.equals("INSTALLATION")?source:0,kind.equals("REPAIR")?source:0,
                " AND t.technician_id=:id").param("id",technician).query().listOfRows().isEmpty());
        db.sql("""
                INSERT INTO technician_jobs(company_id,technician_id,kind,source_id,starts_at,ends_at,deadline,status)
                VALUES(?,?,?,?,?,?,LEAST(?,TIMESTAMPADD(MINUTE,?,UTC_TIMESTAMP(6))),'OFFERED')
                """).params(company,technician,kind,source,start,end,start,minutes).update();
        record(current(kind,source).orElseThrow(),"EV_COMPANY:"+company,null);
    }

    private LocalDateTime now() { return LocalDateTime.now(ZoneOffset.UTC); }

    public void start(String kind,long source) {
        var job=current(kind,source);
        if (job.isEmpty()) {
            check(db.sql("""
                    SELECT status FROM technician_jobs WHERE kind=? AND source_id=? ORDER BY id DESC LIMIT 1
                    """).params(kind,source).query(String.class).optional()
                    .map(s->!Set.of("DECLINED","EXPIRED").contains(s)).orElse(true));
            return;
        }
        Job j=job.get();
        check(Set.of("ACCEPTED","ON_THE_WAY","CHECKED_IN").contains(j.status));
        requirePortal(j.companyId,j.technicianId);
        check(db.sql("SELECT COUNT(*) FROM technician_jobs WHERE technician_id=? AND status='IN_PROGRESS'")
                .param(j.technicianId).query(Long.class).single()==0);
        transition(j,"EV_COMPANY:"+j.companyId,"IN_PROGRESS",null);
    }

    public void startAssigned(String kind,long source,long technician) {
        if (db.sql("SELECT technician_id FROM technician_accounts WHERE technician_id=? AND activated_at IS NOT NULL")
                .param(technician).query(Long.class).optional().isPresent()) start(kind,source);
    }

    public void requireIdle(long technician) {
        check(db.sql("SELECT COUNT(*) FROM technician_jobs WHERE technician_id=? AND current_source IS NOT NULL")
                .param(technician).query(Long.class).single()==0);
    }

    public void requireSurveyClosed(long requestId) {
        check(current("SURVEY",requestId).isEmpty());
    }

    public void finish(String kind,long source,String state) {
        current(kind,source).ifPresent(j->transition(j,"SYSTEM",state,null));
    }

    private void record(Job job,String actor,String reason) {
        db.sql("""
                INSERT INTO technician_job_history(job_id,version,actor,status,reason) VALUES(?,?,?,?,?)
                """).params(job.id,job.version,actor,job.status,reason).update();
        for (String recipient:List.of("TECHNICIAN:"+job.technicianId,"EV_COMPANY:"+job.companyId))
            events.record(recipient,"JOB_"+job.status,"TECHNICIAN_JOB",job.id);
    }

    private Job transition(Job job,String actor,String state,String reason) {
        check(db.sql("UPDATE technician_jobs SET status=?,version=version+1 WHERE id=? AND version=?")
                .params(state,job.id,job.version).update()==1);
        Job updated=load(job.id);
        record(updated,actor,reason);
        return updated;
    }

    private Job load(long id) {
        return db.sql("SELECT * FROM technician_jobs WHERE id=? FOR UPDATE")
                .param(id).query(Job.class).optional().orElseThrow(TechnicianAccounts::missing);
    }

    Job decide(Jwt jwt,long id,String action,Decision input) {
        Job j=load(id);
        if (j.technicianId!=account(jwt)) throw missing();
        check(j.version==input.version);
        String next=switch(action) {
            case "accept","decline" -> {
                check(j.status.equals("OFFERED") && now().isBefore(j.deadline));
                boolean decline=action.equals("decline");
                check(!decline || input.reason!=null && !input.reason.isBlank());
                yield decline?"DECLINED":"ACCEPTED";
            }
            case "depart" -> {
                check(j.status.equals("ACCEPTED"));
                yield "ON_THE_WAY";
            }
            case "check-in" -> {
                check(j.status.equals("ON_THE_WAY"));
                yield "CHECKED_IN";
            }
            default -> throw missing();
        };
        return transition(j,jwt.getSubject(),next,input.reason);
    }

    @Scheduled(fixedDelay=30000)
    public void expire() {
        db.sql("""
                SELECT * FROM technician_jobs WHERE status='OFFERED' AND deadline<=UTC_TIMESTAMP(6)
                ORDER BY deadline LIMIT 100 FOR UPDATE SKIP LOCKED
                """).query(Job.class).list().forEach(j->transition(j,"SYSTEM","EXPIRED","Acceptance deadline passed"));
    }
}
