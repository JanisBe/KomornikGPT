package com.janis.komornikgpt.auth;

import com.janis.komornikgpt.user.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class GoogleMobileSignInServiceTest {
    private static final String CLIENT_ID = "test.apps.googleusercontent.com";
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

    private static void assertRejected(GoogleMobileSignInService signIn, RSAKey key, JWTClaimsSet claims)
            throws JOSEException {
        String token = sign(key, claims);
        assertThrows(ResponseStatusException.class, () -> signIn.authenticate(token, VERIFIER));
    }

    private static String sign(RSAKey key, JWTClaimsSet claims) throws JOSEException {
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    @Test
    void acceptsOnlyVerifiedGoogleTokenForThisClientAndOneSignInAttempt() throws Exception {
        RSAKey googleKey = new RSAKeyGenerator(2048).keyID("test").generate();
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID("test").generate();
        byte[] jwks = new JWKSet(googleKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/keys", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwks.length);
                exchange.getResponseBody().write(jwks);
            }
        });
        server.start();
        try {
            CustomOAuth2UserService users = mock(CustomOAuth2UserService.class);
            GoogleMobileSignInService signIn = new GoogleMobileSignInService(CLIENT_ID,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/keys", new MobileSignInService(), users);
            var challenge = signIn.begin(CHALLENGE);
            assertEquals(CLIENT_ID, challenge.clientId());
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("https://accounts.google.com")
                    .audience(CLIENT_ID)
                    .subject("google-test-user")
                    .expirationTime(Date.from(Instant.now().plusSeconds(120)))
                    .claim("nonce", challenge.nonce())
                    .claim("email", "konto@gmail.com")
                    .claim("email_verified", true)
                    .claim("given_name", "Jan")
                    .claim("family_name", "Testowy")
                    .build();

            String invalidToken = sign(otherKey, claims);
            assertThrows(ResponseStatusException.class, () -> signIn.authenticate(invalidToken, VERIFIER));
            assertRejected(signIn, googleKey, new JWTClaimsSet.Builder(claims).audience("other").build());
            assertRejected(signIn, googleKey, new JWTClaimsSet.Builder(claims).issuer("https://example.com").build());
            assertRejected(signIn, googleKey, new JWTClaimsSet.Builder(claims)
                    .expirationTime(Date.from(Instant.now().minusSeconds(120))).build());
            assertRejected(signIn, googleKey, new JWTClaimsSet.Builder(claims).claim("email_verified", false).build());
            assertRejected(signIn, googleKey, new JWTClaimsSet.Builder(claims).claim("email", "konto@example.com").build());
            verifyNoInteractions(users);

            when(users.findOrCreateUser("konto@gmail.com", "Jan", "Testowy")).thenReturn(User.builder().id(19L).build());
            String validToken = sign(googleKey, claims);
            assertEquals(19L, signIn.authenticate(validToken, VERIFIER));
            assertThrows(ResponseStatusException.class, () -> signIn.authenticate(validToken, VERIFIER));
            verify(users).findOrCreateUser("konto@gmail.com", "Jan", "Testowy");
        } finally {
            server.stop(0);
        }
    }
}
