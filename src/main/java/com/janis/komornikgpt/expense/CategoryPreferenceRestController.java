package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/category-preferences")
@RequiredArgsConstructor
public class CategoryPreferenceRestController {
    private final CategoryPreferenceService service;

    @GetMapping
    public ResponseEntity<CategoryPreferenceService.Settings> suggestions(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.load(principal.getName()));
    }

    @PutMapping
    public ResponseEntity<CategoryPreferenceService.Settings> update(Principal principal, @RequestBody Update update) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.update(principal.getName(),
                update.automatic(), update.name(), update.category(), update.forget()));
    }

    public record Update(Boolean automatic, String name, ExpenseCategory category, boolean forget) {
    }
}
