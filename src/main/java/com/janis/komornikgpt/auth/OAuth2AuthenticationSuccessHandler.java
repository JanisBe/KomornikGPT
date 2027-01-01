package com.janis.komornikgpt.auth;

import com.janis.komornikgpt.user.Role;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import static com.janis.komornikgpt.config.SlowOperationTimingFilter.measure;

@Component
@RequiredArgsConstructor
@Slf4j
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final HttpCookieOAuth2AuthorizationRequestRepository httpCookieOAuth2AuthorizationRequestRepository;

    @Value("${jwt.cookie.name}")
    private String cookieName;

    @Value("${jwt.refresh.cookie.name}")
    private String refreshCookieName;

    @Value("${jwt.cookie.expiration}") // Default 15 mins
    private int cookieExpiration;

    @Value("${jwt.refresh.expirationMs:604800000}") // Default 7 days
    private Long refreshTokenDurationMs;

    @Value("${jwt.cookie.secure:true}")
    private boolean cookieSecure;

    @Value("${jwt.cookie.domain:}")
    private String cookieDomain;

    @Value("${frontend.url:http://localhost:8080}")
    private String frontendUrl;
    @Override
    public void onAuthenticationSuccess(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                        @NonNull Authentication authentication) throws IOException {
        OAuth2AuthenticationToken oauthToken = (OAuth2AuthenticationToken) authentication;
        OAuth2User oAuth2User = oauthToken.getPrincipal();
        Map<String, Object> attributes = oAuth2User.getAttributes();

        String email = User.normalizeEmail((String) attributes.get("email"));
        if (email == null) {
            log.error("Email not found from OAuth2 provider");
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_found"), "Email not found from OAuth2 provider");
        }

        User user = measure("local_account", () -> measure("success_handler_account_lookup", () -> userRepository.findByEmail(email))
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .email(email)
                            .username(email)
                            .name((String) attributes.get("given_name"))
                            .surname((String) attributes.get("family_name"))
                            .role(Role.USER)
                            .enabled(true)
                            .requiresPasswordSetup(true)
                            .password(measure("account_password_hash", () -> passwordEncoder.encode(UUID.randomUUID().toString())))
                            .build();
                    return measure("account_insert", () -> userRepository.save(newUser));
                }));
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(authToken);

        httpCookieOAuth2AuthorizationRequestRepository.removeAuthorizationRequestCookies(request, response);

        String token = measure("access_token_creation", () -> jwtTokenProvider.generateToken(user));
        RefreshToken refreshToken = measure("refresh_session_creation", () -> refreshTokenService.createRefreshToken(user.getId()));

        Cookie cookie = CookieUtils.createCookie(cookieName, token, cookieExpiration, cookieSecure, cookieDomain, "Lax", cookieSecure);
        Cookie refreshCookie = CookieUtils.createCookie(refreshCookieName, refreshToken.getToken(), (int) (refreshTokenDurationMs / 1000), cookieSecure, cookieDomain, "Lax", cookieSecure);

        response.addCookie(cookie);
        response.addCookie(refreshCookie);


        String url = this.frontendUrl + "/auth/callback";
        if (user.isRequiresPasswordSetup()) {
            String targetUrl = UriComponentsBuilder.fromUriString(url)
                    .queryParam("requiresPassword", user.isRequiresPasswordSetup())
                    .build().toUriString();
            getRedirectStrategy().sendRedirect(request, response, targetUrl);
            return;
        }
        getRedirectStrategy().sendRedirect(request, response, url);
    }
}
