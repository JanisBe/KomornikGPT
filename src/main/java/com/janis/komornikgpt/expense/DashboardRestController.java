package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequiredArgsConstructor
public class DashboardRestController {
    private final DashboardService dashboard;

    @GetMapping("/api/v1/dashboard")
    public ResponseEntity<DashboardDto> getDashboard(Principal principal, @RequestParam(defaultValue = "false") boolean pln) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(dashboard.load(principal.getName(), pln));
    }
}
