package com.evms.Ev.managment.System.charger;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class ChargerController {
    private final ChargerRegistry registry;
    private static final String CUSTOMER = "/api/customers/chargers";
    private static final String COMPANY = "/api/companies/chargers";
    private static final String ADMIN = "/api/admins/chargers";

    @GetMapping({CUSTOMER,COMPANY,ADMIN})
    public List<ChargerRegistry.Asset> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required=false) String serialNumber, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return registry.list(jwt,serialNumber,page,size);
    }

    @GetMapping({CUSTOMER+"/{id}",COMPANY+"/{id}",ADMIN+"/{id}"})
    public ChargerRegistry.Asset get(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return registry.get(jwt,id);
    }

    @GetMapping({CUSTOMER+"/{id}/history",COMPANY+"/{id}/history",ADMIN+"/{id}/history"})
    public List<ChargerRegistry.History> history(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return registry.history(jwt,id);
    }

    @PostMapping(ADMIN+"/installations/{requestId}")
    public ChargerRegistry.Asset register(@AuthenticationPrincipal Jwt jwt,@PathVariable long requestId) {
        return registry.get(jwt,registry.register(requestId,jwt.getSubject()));
    }

    @PatchMapping(ADMIN+"/{id}")
    public ChargerRegistry.Asset correct(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @Valid @RequestBody ChargerRegistry.Change body) {
        return registry.correct(jwt,id,body);
    }

    @PostMapping(ADMIN+"/{id}/replace")
    public ChargerRegistry.Asset replace(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @Valid @RequestBody ChargerRegistry.Change body) {
        return registry.replace(jwt,id,body);
    }

    @PostMapping(ADMIN+"/{id}/decommission")
    public ChargerRegistry.Asset retire(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
            @Valid @RequestBody ChargerRegistry.Retirement body) {
        return registry.decommission(jwt,id,body);
    }
}
