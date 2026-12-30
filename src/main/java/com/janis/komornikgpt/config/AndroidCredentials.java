package com.janis.komornikgpt.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

@Component
class AndroidCredentials {
    private static final String APP_ID = "com.janis.komornikgpt.android";
    private static final Pattern SHA256 = Pattern.compile("[0-9A-F]{2}(:[0-9A-F]{2}){31}");
    private final List<Map<String, Object>> statements;

    private final Set<String> origins = new HashSet<>();

    AndroidCredentials(
            @Value("${android.app-links.release-fingerprints:}") String release,
            @Value("${android.app-links.debug-fingerprints:}") String debug,
            @Value("${android.passkeys.enable-debug:false}") boolean debugPasskeys) {
        List<Map<String, Object>> configured = new ArrayList<>();
        addStatement(configured, APP_ID, release, true);
        addStatement(configured, APP_ID + ".debug", debug, debugPasskeys);
        statements = List.copyOf(configured);
    }

    private void addStatement(List<Map<String, Object>> statements, String packageName, String fingerprints, boolean passkeys) {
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
        List<String> relations = new ArrayList<>();
        relations.add("delegate_permission/common.handle_all_urls");
        if (passkeys) {
            relations.add("delegate_permission/common.get_login_creds");
            for (String fingerprint : certificates) {
                byte[] digest = HexFormat.ofDelimiter(":").parseHex(fingerprint);
                origins.add("android:apk-key-hash:" + Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
            }
        }
        statements.add(Map.of(
                "relation", List.copyOf(relations),
                "target", Map.of(
                        "namespace", "android_app",
                        "package_name", packageName,
                        "sha256_cert_fingerprints", certificates)));
    }

    Set<String> origins() {
        return Set.copyOf(origins);
    }

    List<Map<String, Object>> statements() {
        return statements;
    }
}
