package com.evms.Ev.managment.System.support;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class SupportController {
    private final SupportService service;

    @PostMapping("/api/customers/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportService.Ticket create(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String key,@RequestBody SupportService.Create request) {
        return service.create(jwt,request,key);
    }
    @GetMapping({"/api/customers/tickets","/api/companies/tickets","/api/admins/tickets"})
    public List<SupportService.Ticket> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) String status) {
        return service.list(jwt,page,size,status);
    }
    @GetMapping({"/api/customers/tickets/{id}","/api/companies/tickets/{id}","/api/admins/tickets/{id}"})
    public SupportService.Ticket get(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return service.get(jwt,id);
    }
    @GetMapping({"/api/customers/tickets/{id}/messages","/api/companies/tickets/{id}/messages",
            "/api/admins/tickets/{id}/messages"})
    public List<SupportService.Entry> messages(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.messages(jwt,id,page,size);
    }
    @GetMapping({"/api/customers/tickets/{id}/history","/api/companies/tickets/{id}/history",
            "/api/admins/tickets/{id}/history"})
    public List<SupportService.History> history(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.history(jwt,id,page,size);
    }
    @PostMapping({"/api/customers/tickets/{id}/messages","/api/companies/tickets/{id}/messages",
            "/api/admins/tickets/{id}/messages"})
    public SupportService.Entry reply(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Message body) {
        return service.message(jwt,id,body.body(),false);
    }
    @PostMapping({"/api/companies/tickets/{id}/notes","/api/admins/tickets/{id}/notes"})
    public SupportService.Entry note(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Message body) {
        return service.message(jwt,id,body.body(),true);
    }
    @PostMapping({"/api/customers/tickets/{id}/escalate","/api/companies/tickets/{id}/escalate",
            "/api/admins/tickets/{id}/escalate"})
    public SupportService.Ticket escalate(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Decision reason) {
        return service.transition(jwt,id,"ESCALATE",reason.reason());
    }
    @PostMapping({"/api/companies/tickets/{id}/resolve","/api/admins/tickets/{id}/resolve"})
    public SupportService.Ticket resolve(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Decision reason) {
        return service.transition(jwt,id,"RESOLVE",reason.reason());
    }
    @PostMapping("/api/customers/tickets/{id}/confirm")
    public SupportService.Ticket confirm(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return service.transition(jwt,id,"CONFIRM",null);
    }
    @PostMapping({"/api/customers/tickets/{id}/reopen","/api/admins/tickets/{id}/reopen"})
    public SupportService.Ticket reopen(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Decision reason) {
        return service.transition(jwt,id,"REOPEN",reason.reason());
    }
    @PostMapping("/api/admins/tickets/{id}/assign")
    public SupportService.Ticket assign(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Assignment body) {
        return service.assign(jwt,id,body.adminId());
    }
    @PatchMapping("/api/admins/tickets/{id}/priority")
    public SupportService.Ticket priority(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @RequestBody SupportService.Priority body) {
        return service.priority(jwt,id,body.value());
    }
}
