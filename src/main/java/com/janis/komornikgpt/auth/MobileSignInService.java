package com.janis.komornikgpt.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
class MobileSignInService {
    private static final Pattern CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Pattern VERIFIER = Pattern.compile("[A-Za-z0-9._~-]{43,128}");
    private static final Duration LIFETIME = Duration.ofMinutes(2);
    private static final int CAPACITY = 1_000;

    private final Map<String, Grant> grants = new HashMap<>();
    private final Map<String, Grant> googleGrants = new HashMap<>();
    private final SecureRandom random = new SecureRandom();

    private static String challenge(String verifier) {
        try {
            return encode(MessageDigest.getInstance("SHA-256").digest(bytes(verifier)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid mobile sign-in code");
    }

    synchronized String issue(Long userId, String challenge) {
        return issue(grants, userId, challenge);
    }

    synchronized String issueGoogleNonce(String challenge) {
        return issue(googleGrants, null, challenge);
    }

    private String issue(Map<String, Grant> grants, Long userId, String challenge) {
        if (challenge == null || !CHALLENGE.matcher(challenge).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid mobile sign-in challenge");
        }
        Instant now = Instant.now();
        grants.values().removeIf(grant -> !grant.expiresAt().isAfter(now));
        if (grants.size() >= CAPACITY) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        byte[] entropy = new byte[32];
        random.nextBytes(entropy);
        String code = encode(entropy);
        grants.put(code, new Grant(userId, challenge, now.plus(LIFETIME)));
        return code;
    }

    synchronized Long redeem(String code, String verifier) {
        return redeem(grants, code, verifier).userId();
    }

    synchronized void redeemGoogleNonce(String nonce, String verifier) {
        redeem(googleGrants, nonce, verifier);
    }

    private Grant redeem(Map<String, Grant> grants, String code, String verifier) {
        if (code == null || !CHALLENGE.matcher(code).matches() || verifier == null || !VERIFIER.matcher(verifier).matches()) {
            throw invalidCode();
        }
        Grant grant = grants.get(code);
        if (grant == null || !grant.expiresAt().isAfter(Instant.now())) {
            grants.remove(code);
            throw invalidCode();
        }
        if (!MessageDigest.isEqual(bytes(grant.challenge()), bytes(challenge(verifier)))) {
            throw invalidCode();
        }
        grants.remove(code);
        return grant;
    }

    private record Grant(Long userId, String challenge, Instant expiresAt) {
    }
}
