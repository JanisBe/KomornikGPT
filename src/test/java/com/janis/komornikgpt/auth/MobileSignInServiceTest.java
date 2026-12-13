package com.janis.komornikgpt.auth;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MobileSignInServiceTest {
    // S256 example from RFC 7636, appendix B.
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

    @Test
    void onlyCorrectVerifierCanRedeemCodeAndCodeIsSingleUse() {
        MobileSignInService signIn = new MobileSignInService();
        String code = signIn.issue(19L, CHALLENGE);

        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> signIn.redeem(code, "X".repeat(43))).getStatusCode());
        assertEquals(19L, signIn.redeem(code, VERIFIER));
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> signIn.redeem(code, VERIFIER)).getStatusCode());
    }

    @Test
    void googleNonceIsSingleUseAndCannotBeRedeemedAsBrowserCode() {
        MobileSignInService signIn = new MobileSignInService();
        String nonce = signIn.issueGoogleNonce(CHALLENGE);
        String code = signIn.issue(19L, CHALLENGE);

        assertThrows(ResponseStatusException.class, () -> signIn.redeem(nonce, VERIFIER));
        assertThrows(ResponseStatusException.class, () -> signIn.redeemGoogleNonce(code, VERIFIER));
        assertThrows(ResponseStatusException.class, () -> signIn.redeemGoogleNonce(nonce, "X".repeat(43)));
        signIn.redeemGoogleNonce(nonce, VERIFIER);
        assertThrows(ResponseStatusException.class, () -> signIn.redeemGoogleNonce(nonce, VERIFIER));
        assertEquals(19L, signIn.redeem(code, VERIFIER));
    }

    @Test
    void rejectsMalformedChallenge() {
        MobileSignInService signIn = new MobileSignInService();
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> signIn.issue(19L, "invalid")).getStatusCode());
    }
}
