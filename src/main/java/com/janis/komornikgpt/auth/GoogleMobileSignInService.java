package com.janis.komornikgpt.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
class GoogleMobileSignInService {
    private final String clientId;
    private final JwtDecoder decoder;
    private final MobileSignInService mobileSignIn;
    private final CustomOAuth2UserService users;

    GoogleMobileSignInService(
            @Value("${spring.security.oauth2.client.registration.google.client-id}") String clientId,
            @Value("${spring.security.oauth2.client.provider.google.jwk-set-uri}") String jwkSetUri,
            MobileSignInService mobileSignIn,
            CustomOAuth2UserService users) {
        this.clientId = clientId;
        this.mobileSignIn = mobileSignIn;
        this.users = users;
        NimbusJwtDecoder googleDecoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        googleDecoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(token -> {
            String issuer = token.getClaimAsString("iss");
            if (("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                    && token.getAudience() != null && token.getAudience().contains(clientId)
                    && token.getExpiresAt() != null && token.getSubject() != null && !token.getSubject().isBlank()) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        })));
        this.decoder = googleDecoder;
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google sign-in");
    }

    Challenge begin(String challenge) {
        requireConfiguration();
        return new Challenge(clientId, mobileSignIn.issueGoogleNonce(challenge));
    }

    Long authenticate(String idToken, String verifier) {
        requireConfiguration();
        if (idToken == null || idToken.isBlank() || idToken.length() > 8192) {
            throw unauthorized();
        }
        Jwt token;
        try {
            token = decoder.decode(idToken);
        } catch (JwtException _) {
            throw unauthorized();
        }
        String email = token.getClaimAsString("email");
        String hostedDomain = token.getClaimAsString("hd");
        // Existing Komornik accounts are identified by email. Only link addresses Google controls.
        if (email == null || email.indexOf('@') <= 0 || !Boolean.TRUE.equals(token.getClaimAsBoolean("email_verified"))
                || !(email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                || (hostedDomain != null && !hostedDomain.isBlank()))) {
            throw unauthorized();
        }
        mobileSignIn.redeemGoogleNonce(token.getClaimAsString("nonce"), verifier);
        return users.findOrCreateUser(email, token.getClaimAsString("given_name"),
                token.getClaimAsString("family_name")).getId();
    }

    private void requireConfiguration() {
        if (!clientId.endsWith(".apps.googleusercontent.com")) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is unavailable");
        }
    }

    record Challenge(String clientId, String nonce) {
    }
}
