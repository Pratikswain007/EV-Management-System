package com.evms.Ev.managment.System.technician;

import com.evms.Ev.managment.System.auth.dto.*;
import com.evms.Ev.managment.System.auth.service.AuthenticationService;
import com.evms.Ev.managment.System.common.enums.AccountType;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequiredArgsConstructor
@Transactional
class TechnicianAccounts {
    static final String COMPANY="/api/companies/technicians";
    static final String SELF="/api/technicians";
    private final JdbcClient db;
    private final CompanyInstallationAccess access;
    private final PasswordEncoder passwords;
    private final AuthenticationService authentication;
    private final SecureRandom random=new SecureRandom();

    static long account(Jwt jwt) { return jwt.<Number>getClaim("accountId").longValue(); }
    static void check(boolean valid) {
        if (!valid) throw new ResponseStatusException(CONFLICT,"Refresh the assignment, status or availability");
    }
    static ResponseStatusException missing() { return new ResponseStatusException(NOT_FOUND); }

    record Invite(@Positive long technicianId,@Email @NotBlank @Size(max=255) String email,
                  @Size(max=100) String designation,@PastOrPresent LocalDate joinedOn) {}
    record Activation(@NotNull @Pattern(regexp="[A-Za-z0-9_-]{43}") String token,
                      @NotBlank @Size(min=8,max=128) String password) {
        public String toString() { return "Activation[redacted]"; }
    }
    record Profile(@Pattern(regexp="[+0-9 -]{7,20}") String phone,@Size(max=500) String address,
                   @Size(max=200) String qualification,@Min(0) @Max(80) Integer experienceYears) {}
    record Shift(@NotNull LocalDateTime startsAt,@NotNull LocalDateTime endsAt) {}
    enum Availability { AVAILABLE, ON_BREAK, OFF_DUTY }
    enum Skill { AC_INSTALLATION, DC_INSTALLATION, SITE_INSPECTION, ELECTRICAL_WIRING,
        TROUBLESHOOTING, REPLACEMENT, PREVENTIVE_MAINTENANCE, FIRMWARE }
    record Skills(@NotNull Set<@NotNull Skill> skills) {}

    private String digest(String token) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.US_ASCII)));
    }

    private void roster(Jwt jwt,long id) {
        access.lockVerifiedCompany(account(jwt));
        db.sql("SELECT technician_id FROM installation_technicians WHERE company_id=? AND technician_id=? AND active=1 FOR UPDATE")
                .params(account(jwt),id).query(Long.class).optional().orElseThrow(TechnicianAccounts::missing);
    }

    @PostMapping(COMPANY+"/invite")
    ResponseEntity<?> invite(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Invite input) throws NoSuchAlgorithmException {
        roster(jwt,input.technicianId);
        var existing=db.sql("SELECT activated_at IS NULL FROM technician_accounts WHERE technician_id=? FOR UPDATE")
                .param(input.technicianId).query(Boolean.class).optional();
        check(existing.orElse(true));
        byte[] bytes=new byte[32];
        random.nextBytes(bytes);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var expiry=LocalDateTime.now(ZoneOffset.UTC).plusHours(24).withNano(0);
        try {
            if (existing.isPresent()) db.sql("DELETE FROM technician_accounts WHERE technician_id=? AND activated_at IS NULL")
                    .param(input.technicianId).update();
            db.sql("""
                    INSERT INTO technician_accounts(technician_id,email,invitation_hash,expires_at,designation,joined_on)
                    VALUES(?,?,?,?,?,?)
                    """).params(input.technicianId,input.email.toLowerCase(Locale.ROOT),digest(token),expiry,
                    input.designation,input.joinedOn).update();
        } catch (DuplicateKeyException e) { throw new ResponseStatusException(CONFLICT,"Email already assigned"); }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("activationCode",token,"expiresAtUtc",expiry));
    }

    @PostMapping(SELF+"/activate")
    @ResponseStatus(NO_CONTENT)
    void activate(@Valid @RequestBody Activation input) throws NoSuchAlgorithmException {
        String hash=digest(input.token);
        var id=db.sql("""
                SELECT a.technician_id FROM technician_accounts a JOIN installation_technicians t USING(technician_id)
                JOIN ev_companies c ON c.company_id=t.company_id
                WHERE a.invitation_hash=? AND a.expires_at>UTC_TIMESTAMP(6) AND t.active=1
                  AND c.status='ACTIVE' AND c.verification_status='VERIFIED' FOR UPDATE
                """).param(hash).query(Long.class).optional().orElseThrow(TechnicianAccounts::missing);
        check(db.sql("""
                UPDATE technician_accounts SET password_hash=?,activated_at=UTC_TIMESTAMP(6),invitation_hash=NULL,expires_at=NULL
                WHERE technician_id=? AND invitation_hash=? AND expires_at>UTC_TIMESTAMP(6)
                """).params(passwords.encode(input.password),id,hash).update()==1);
    }

    @PostMapping(SELF+"/login")
    LoginResponse login(@Valid @RequestBody LoginRequest input) {
        try { return authentication.login(AccountType.TECHNICIAN,input); }
        catch (BadCredentialsException e) { throw new ResponseStatusException(UNAUTHORIZED); }
    }

    @GetMapping(SELF+"/profile")
    Object profile(@AuthenticationPrincipal Jwt jwt) { return details(account(jwt)); }

    @GetMapping({COMPANY+"/{id}","/api/admins/technicians/{id}"})
    Object inspect(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        if ("EV_COMPANY".equals(jwt.getClaimAsString("accountType"))) {
            db.sql("SELECT technician_id FROM installation_technicians WHERE company_id=? AND technician_id=?")
                    .params(account(jwt),id).query(Long.class).optional().orElseThrow(TechnicianAccounts::missing);
        }
        return details(id);
    }

    private Object details(long id) {
        var profile=db.sql("""
                SELECT t.technician_id,t.employee_code,t.display_name,t.company_id,t.active,a.email,a.activated_at,
                       a.phone,a.address,a.qualification,a.experience_years,a.designation,a.joined_on,a.availability
                FROM installation_technicians t LEFT JOIN technician_accounts a USING(technician_id)
                WHERE t.technician_id=?
                """).param(id).query().listOfRows().stream().findFirst().orElseThrow(TechnicianAccounts::missing);
        return Map.of("profile",profile,"skills",db.sql("SELECT skill FROM technician_skills WHERE technician_id=? ORDER BY skill")
                .param(id).query(String.class).list(),"shifts",db.sql("""
                SELECT starts_at,ends_at FROM technician_shifts WHERE technician_id=? AND ends_at>UTC_TIMESTAMP()
                ORDER BY starts_at
                """).param(id).query().listOfRows());
    }

    @PutMapping(SELF+"/profile")
    Object edit(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Profile input) {
        db.sql("UPDATE technician_accounts SET phone=?,address=?,qualification=?,experience_years=? WHERE technician_id=?")
                .params(input.phone,input.address,input.qualification,input.experienceYears,account(jwt)).update();
        return details(account(jwt));
    }

    @PutMapping(COMPANY+"/{id}/skills")
    void skills(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Skills input) {
        roster(jwt,id);
        db.sql("DELETE FROM technician_skills WHERE technician_id=?").param(id).update();
        for (Skill skill:input.skills) db.sql("INSERT INTO technician_skills VALUES(?,?)").params(id,skill.name()).update();
    }

    @PutMapping(COMPANY+"/{id}/shifts")
    void shifts(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody @Size(max=100) List<@Valid @NotNull Shift> input) {
        roster(jwt,id);
        check(db.sql("SELECT COUNT(*) FROM technician_jobs WHERE technician_id=? AND current_source IS NOT NULL")
                .param(id).query(Long.class).single()==0);
        db.sql("DELETE FROM technician_shifts WHERE technician_id=?").param(id).update();
        LocalDateTime previous=null;
        for (Shift shift:input) {
            check(shift.startsAt.isBefore(shift.endsAt) && !shift.endsAt.isAfter(shift.startsAt.plusDays(1))
                    && (previous==null || !shift.startsAt.isBefore(previous))
                    && shift.startsAt.getNano()==0 && shift.endsAt.getNano()==0);
            db.sql("INSERT INTO technician_shifts VALUES(?,?,?)").params(id,shift.startsAt,shift.endsAt).update();
            previous=shift.endsAt;
        }
    }

    @PutMapping(SELF+"/availability")
    void availability(@AuthenticationPrincipal Jwt jwt,@RequestParam Availability status) {
        db.sql("UPDATE technician_accounts SET availability=? WHERE technician_id=?").params(status.name(),account(jwt)).update();
    }
}
