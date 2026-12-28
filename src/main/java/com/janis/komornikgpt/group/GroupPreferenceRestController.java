package com.janis.komornikgpt.group;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/groups")
@RequiredArgsConstructor
public class GroupPreferenceRestController {
    private final GroupPreferenceService preferences;

    @GetMapping("/preferences")
    public ResponseEntity<List<GroupPreferenceDto>> preferences(Principal principal) {
        return ResponseEntity.ok(preferences.list(principal.getName()));
    }

    @PutMapping("/preferences")
    public ResponseEntity<GroupPreferenceDto> preferences(Principal principal, @Valid @RequestBody GroupPreferenceDto request) {
        return ResponseEntity.ok(preferences.save(principal.getName(), request));
    }
}
