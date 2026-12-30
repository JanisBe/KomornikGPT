package com.janis.komornikgpt.config;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AndroidCredentialsTest {
    private static final String RELEASE = "00:".repeat(31) + "00";
    private static final String DEBUG = "FF:".repeat(31) + "FF";

    @Test
    void onlyReleaseSharesCredentialsByDefault() {
        var config = new AndroidCredentials(RELEASE, DEBUG, false);
        assertEquals(Set.of("android:apk-key-hash:" + "A".repeat(43)), config.origins());
        assertEquals(List.of("delegate_permission/common.handle_all_urls", "delegate_permission/common.get_login_creds"),
                config.statements().getFirst().get("relation"));
        assertEquals(List.of("delegate_permission/common.handle_all_urls"),
                config.statements().getLast().get("relation"));
    }

    @Test
    void debugRequiresOptInAndValidCertificate() {
        assertTrue(new AndroidCredentials("", DEBUG, false).origins().isEmpty());
        assertEquals(Set.of("android:apk-key-hash:" + "_".repeat(42) + "8"),
                new AndroidCredentials("", DEBUG, true).origins());
        assertThrows(IllegalArgumentException.class, () -> new AndroidCredentials("", "invalid", true));
    }
}
