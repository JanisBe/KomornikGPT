package com.janis.komornikgpt.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

@RestController
class AndroidAssetLinksController {
    private static final String APP_ID = "com.janis.komornikgpt.android";
    private static final Pattern SHA256 = Pattern.compile("[0-9A-F]{2}(:[0-9A-F]{2}){31}");
    private final List<Map<String, Object>> statements;

    AndroidAssetLinksController(
            @Value("${android.app-links.release-fingerprints:}") String release,
            @Value("${android.app-links.debug-fingerprints:}") String debug) {
        List<Map<String, Object>> configured = new ArrayList<>();
        addStatement(configured, APP_ID, release);
        addStatement(configured, APP_ID + ".debug", debug);
        statements = List.copyOf(configured);
    }

    private static void addStatement(List<Map<String, Object>> statements, String packageName, String fingerprints) {
        List<String> certificates = Arrays.stream(fingerprints.split(","))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .map(value -> value.toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        if (certificates.isEmpty()) return;
        if (!certificates.stream().allMatch(value -> SHA256.matcher(value).matches())) {
            throw new IllegalArgumentException("Invalid Android signing certificate fingerprint for " + packageName);
        }
        statements.add(Map.of(
                "relation", List.of("delegate_permission/common.handle_all_urls"),
                "target", Map.of(
                        "namespace", "android_app",
                        "package_name", packageName,
                        "sha256_cert_fingerprints", certificates)));
    }

    @GetMapping(value = "/.well-known/assetlinks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<Map<String, Object>>> assetLinks() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5))).body(statements);
    }
}
