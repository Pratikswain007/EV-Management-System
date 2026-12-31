package com.evms.Ev.managment.System.technician;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.evms.Ev.managment.System.technician.TechnicianAccounts.*;
import static com.evms.Ev.managment.System.technician.TechnicianJobs.*;

@RestController
@RequiredArgsConstructor
class JobController {
    private static final String ADMIN="/api/admins/technicians";
    private final JdbcClient db;
    private final TechnicianJobs jobs;

    @PostMapping(COMPANY+"/surveys/{requestId}")
    Job survey(@AuthenticationPrincipal Jwt jwt,@PathVariable long requestId,@Valid @RequestBody Survey input) {
        return jobs.survey(jwt,requestId,input);
    }

    @PostMapping(COMPANY+"/surveys/jobs/{id}/{action:start|complete|cancel}")
    Job surveyAction(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable String action,
                     @Valid @RequestBody Decision input) {
        return jobs.surveyAction(jwt,id,action,input);
    }

    @GetMapping(COMPANY+"/availability")
    Object available(@AuthenticationPrincipal Jwt jwt,@RequestParam LocalDateTime start,
                     @RequestParam LocalDateTime end,@RequestParam(required=false) Skill skill) {
        String filter=skill==null?"":" AND EXISTS(SELECT 1 FROM technician_skills s WHERE s.technician_id=t.technician_id AND skill=:skill)";
        var query=jobs.calendar(account(jwt),start,end,0,0,filter+" ORDER BY t.technician_id");
        if (skill!=null) query.param("skill",skill.name());
        return query.query().listOfRows();
    }

    private String scope(Jwt jwt) {
        return switch(jwt.getClaimAsString("accountType")) {
            case "ADMIN" -> "1=1";
            case "EV_COMPANY" -> "company_id="+account(jwt);
            case "TECHNICIAN" -> "technician_id="+account(jwt);
            default -> throw missing();
        };
    }

    @GetMapping({SELF+"/jobs",COMPANY+"/jobs",ADMIN+"/jobs"})
    List<Job> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page) {
        return db.sql("SELECT * FROM technician_jobs WHERE "+scope(jwt)+" ORDER BY id DESC LIMIT 50 OFFSET ?")
                .param(page*50L).query(Job.class).list();
    }

    @GetMapping({SELF+"/jobs/{id}",COMPANY+"/jobs/{id}",ADMIN+"/jobs/{id}"})
    Object detail(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        Job job=db.sql("SELECT * FROM technician_jobs WHERE id=? AND "+scope(jwt)).param(id)
                .query(Job.class).optional().orElseThrow(TechnicianAccounts::missing);
        var history=db.sql("SELECT * FROM technician_job_history WHERE job_id=? ORDER BY version")
                .param(id).query().listOfRows();
        if (!Set.of("ACCEPTED","ON_THE_WAY","CHECKED_IN","IN_PROGRESS").contains(job.status()))
            return Map.of("job",job,"history",history);
        String source=switch(job.kind()) {
            case "INSTALLATION","SURVEY" -> "SELECT request_id FROM installation_requests WHERE request_id=?";
            case "RENEWAL_INSPECTION" -> "SELECT a.request_id FROM installed_chargers a JOIN warranty_requests r USING(asset_id) WHERE r.id=?";
            case "REPAIR","INSPECTION","REPLACEMENT" -> "SELECT request_id FROM warranty_claims WHERE id=?";
            default -> throw missing();
        };
        var site=db.sql("""
                SELECT installation_address,city,state,country,postal_code FROM installation_requests
                WHERE company_id=? AND request_id IN (
                """+source+")").params(job.companyId(),job.sourceId()).query().listOfRows();
        return Map.of("job",job,"history",history,"site",site);
    }

    @GetMapping(SELF+"/dashboard")
    Object dashboard(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("totals",db.sql("""
                SELECT status,COUNT(*) AS total FROM technician_jobs WHERE technician_id=? GROUP BY status
                """).param(account(jwt)).query().listOfRows(),
                "upcoming",db.sql("""
                SELECT * FROM technician_jobs WHERE technician_id=? AND current_source IS NOT NULL
                ORDER BY starts_at LIMIT 50
                """).param(account(jwt)).query(Job.class).list());
    }

    @PostMapping(SELF+"/jobs/{id}/{action:accept|decline|depart|check-in}")
    Job decide(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable String action,
               @Valid @RequestBody Decision input) {
        return jobs.decide(jwt,id,action,input);
    }
}
