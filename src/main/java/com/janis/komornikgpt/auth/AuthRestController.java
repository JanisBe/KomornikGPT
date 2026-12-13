package com.janis.komornikgpt.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Auth", description = "Endpointy do logowania, wylogowywania i zarządzania tokenami")
public class AuthRestController {

    private final AuthService authService;
    private final MobileSignInService mobileSignInService;
    private final GoogleMobileSignInService googleMobileSignInService;

    @PostMapping("/login")
    @Operation(summary = "Zaloguj użytkownika", description = "Autoryzuje użytkownika i ustawia ciasteczka z JWT oraz Refresh Token.")
    public ResponseEntity<CurrentUserResponse> login(@RequestBody LoginRequest request, HttpServletResponse response) {
        CurrentUserResponse authResponse = authService.login(request, response);
        return ResponseEntity.ok(authResponse);
    }

    @GetMapping("/user")
    @Operation(summary = "Pobierz zalogowanego użytkownika", description = "Zwraca skrócone dane powiązane z aktualnym tokenem JWT.")
    public ResponseEntity<CurrentUserResponse> getCurrentUser() {
        return ResponseEntity.ok(authService.getCurrentUser());
    }

    @PostMapping("/mobile/code")
    public ResponseEntity<MobileCode> issueMobileCode(@RequestBody MobileChallenge request) {
        CurrentUserResponse user = authService.getCurrentUser();
        if (!user.authenticated() || user.id() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new MobileCode(mobileSignInService.issue(user.id(), request.challenge())));
    }

    @PostMapping("/mobile/exchange")
    public ResponseEntity<CurrentUserResponse> exchangeMobileCode(
            @RequestBody MobileExchange request, HttpServletResponse response) {
        Long userId = mobileSignInService.redeem(request.code(), request.verifier());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.loginFromMobileCode(userId, response));
    }

    public record MobileChallenge(String challenge) {
    }

    public record MobileCode(String code) {
    }

    public record MobileExchange(String code, String verifier) {
    }

    @PostMapping("/mobile/google/challenge")
    public ResponseEntity<GoogleChallengeResponse> beginGoogleSignIn(@RequestBody MobileChallenge request) {
        var challenge = googleMobileSignInService.begin(request.challenge());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new GoogleChallengeResponse(challenge.clientId(), challenge.nonce()));
    }

    @PostMapping("/mobile/google")
    public ResponseEntity<CurrentUserResponse> googleSignIn(
            @RequestBody GoogleSignIn request, HttpServletResponse response) {
        Long userId = googleMobileSignInService.authenticate(request.idToken(), request.verifier());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.loginFromMobileCode(userId, response));
    }

    public record GoogleChallengeResponse(String clientId, String nonce) {
    }

    public record GoogleSignIn(String idToken, String verifier) {
    }

    @PostMapping("/refresh")
    @Operation(summary = "Odśwież token JWT", description = "Na podstawie ważnego Refresh Tokena wydaje nowy JWT Access Token.")
    public ResponseEntity<MessageResponse> refreshToken(HttpServletRequest request, HttpServletResponse response) {
        return authService.refreshToken(request, response)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.FORBIDDEN).body(new MessageResponse("Refresh Token is invalid or empty!")));
    }

    @PostMapping("/logout")
    @Operation(summary = "Wyloguj użytkownika", description = "Usuwa tokeny z bazy oraz czyści ciasteczka przeglądarki.")
    public ResponseEntity<MessageResponse> logout(HttpServletResponse response) {
        return ResponseEntity.ok(authService.logout(response));
    }

    @GetMapping("/webauthn/credentials")
    @Operation(summary = "Pobierz listę zarejestrowanych kluczy WebAuthn", description = "Zwraca klucze biometryczne zalogowanego użytkownika.")
    public ResponseEntity<List<WebAuthnCredentialDto>> getWebAuthnCredentials() {
        return ResponseEntity.ok(authService.getCurrentUserWebAuthnCredentials());
    }

    @DeleteMapping("/webauthn/credentials/{id}")
    @Operation(summary = "Usuń zarejestrowany klucz WebAuthn", description = "Usuwa powiązany klucz biometryczny użytkownika.")
    public ResponseEntity<Void> deleteWebAuthnCredential(@PathVariable Long id) {
        authService.deleteWebAuthnCredential(id);
        return ResponseEntity.noContent().build();
    }
}
