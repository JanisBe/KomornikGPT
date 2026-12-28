package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CategoryPreferenceService {
    private final CategoryPreferenceRepository repository;
    private final ActivityService activity;

    static String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('ł', 'l'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^\\p{L}]+", " ").strip();
    }

    private static String key(String text) {
        String name = normalize(text);
        if (name.length() < 2 || name.length() > 255) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return name;
    }

    static List<Entry> rank(List<CategoryPreferenceRepository.Example> examples,
                            List<CategoryPreferenceRepository.Preference> preferences, Instant now) {
        var entries = new TreeMap<String, Entry>();
        var cutoffs = new HashMap<String, Instant>();
        for (var pref : preferences) {
            if (pref.category() != null) entries.put(pref.name(), new Entry(pref.name(), true, 0,
                    List.of(new Choice(pref.category(), 100))));
            if (pref.forgottenAt() != null) cutoffs.put(pref.name(), pref.forgottenAt());
        }
        var votes = new HashMap<String, Map<ExpenseCategory, Double>>();
        var counts = new HashMap<String, Map<ExpenseCategory, Integer>>();
        for (var example : examples) {
            String name = normalize(example.name());
            if (name.length() < 2 || entries.containsKey(name) ||
                    !example.time().isAfter(cutoffs.getOrDefault(name, Instant.MIN))) continue;
            // Keep a quarter of the vote long-term. The remaining weight halves every 90 days.
            long days = Math.max(0, ChronoUnit.DAYS.between(example.time(), now));
            double weight = (0.25 + 0.75 * Math.pow(0.5, days / 90.0)) * (example.legacy() ? 0.25 : 1);
            votes.computeIfAbsent(name, ignored -> new LinkedHashMap<>()).merge(example.category(), weight, Double::sum);
            if (!example.legacy()) counts.computeIfAbsent(name, ignored -> new EnumMap<>(ExpenseCategory.class))
                    .merge(example.category(), 1, Integer::sum);
        }
        votes.forEach((name, totals) -> {
            double sum = totals.values().stream().mapToDouble(Double::doubleValue).sum();
            var options = totals.entrySet().stream().sorted(Map.Entry.<ExpenseCategory, Double>comparingByValue().reversed())
                    .limit(3).map(e -> new Choice(e.getKey(), (int) Math.floor(100 * (e.getValue() / sum) + 1e-8))).toList();
            int verified = counts.getOrDefault(name, Map.of()).getOrDefault(options.getFirst().category(), 0);
            entries.put(name, new Entry(name, false, verified, options));
        });
        return List.copyOf(entries.values());
    }

    @Transactional(readOnly = true)
    public Settings load(String username) {
        return load(activity.viewer(username).getId());
    }

    private Settings load(long user) {
        return new Settings(repository.automatic(user),
                rank(repository.examples(user), repository.preferences(user), Instant.now()));
    }

    @Transactional
    public Settings update(String username, Boolean automatic, String name, ExpenseCategory category, boolean forget) {
        long user = activity.viewer(username).getId();
        if (automatic != null) repository.setAutomatic(user, automatic);
        else if (forget) repository.forget(user, key(name));
        else if (category != null && category != ExpenseCategory.NO_CATEGORY_GENERAL)
            repository.setRule(user, key(name), category);
        else throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return load(user);
    }

    public record Settings(boolean automatic, List<Entry> entries) {
    }

    public record Entry(String name, boolean rule, int count, List<Choice> choices) {
    }

    public record Choice(ExpenseCategory category, int percent) {
    }
}
