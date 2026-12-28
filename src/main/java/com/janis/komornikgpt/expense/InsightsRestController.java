package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class InsightsRestController {
    private final ActivityService activity;
    private final AnalyticsService analytics;

    @GetMapping("/activity")
    public ResponseEntity<List<ActivityDto>> history(Principal principal, @RequestParam(required = false) Long groupId,
                                                     @RequestParam(required = false) Long before) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                activity.history(principal.getName(), groupId, before == null ? Long.MAX_VALUE : before));
    }

    @PostMapping("/activity/{id}/undo")
    public ResponseEntity<Void> undo(Principal principal, @PathVariable long id) {
        activity.undo(principal.getName(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/analytics")
    public ResponseEntity<AnalyticsDto> stats(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(analytics.load(principal.getName()));
    }
}
