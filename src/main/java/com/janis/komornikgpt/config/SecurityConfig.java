package com.janis.komornikgpt.config;

import com.janis.komornikgpt.auth.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.header.writers.XXssProtectionHeaderWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.webauthn.authentication.WebAuthnAuthenticationFilter;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    public static final String[] STATIC_RESOURCES = {
            "/index.html",
            "/*.ico",
            "/*.png",
            "/*.gif",
            "/*.svg",
            "/*.jpg",
            "/*.html",
            "/*.json",
            "/*.css",
            "/*.js",
            "/media/*.woff2",
            "/manifest.webmanifest",
            "/icons/**",
            "/assets/**"
    };

    public static final String[] SWAGGER_RESOURCES = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };

    public static final String[] PUBLIC_API_GET = {
            "/api/auth/**",
            "/api/users/check/username",
            "/api/users/check/email",
            "/api/pwd/confirm-email",
            "/.well-known/**",
            "/api/webauthn/**"
    };

    public static final String[] PUBLIC_API_POST = {
            "/api/auth/login",
            "/api/auth/mobile/exchange",
            "/api/auth/mobile/google/challenge",
            "/api/auth/mobile/google",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/users/register",
            "/api/pwd/forgot-password",
            "/api/pwd/reset-password",
            "/api/pwd/set-password-with-token",
            "/login/webauthn",
            "/webauthn/authenticate/options"
    };

    public static final String[] OAUTH_URLS = {
            "/auth/callback",
            "/mobile-auth",
            "/mobile-auth/complete",
            "/login",
            "/login/**",
            "/oauth2/**"
    };

    public static final String[] ALLOWED_ORIGINS = {
            "http://localhost:4200",
            "http://localhost:80",
            "https://localhost:80",
            "https://127.0.0.1:80",
            "http://localhost",
            "http://127.0.0.1",
            "http://127.0.0.1:80",
            "https://komornik.uno",
            "https://www.komornik.uno"
    };
    private final OAuth2AuthenticationSuccessHandler oAuth2AuthenticationSuccessHandler;
    private final OAuth2AuthenticationFailureHandler oAuth2AuthenticationFailureHandler;
    private final WebAuthnAuthenticationSuccessHandler webAuthnAuthenticationSuccessHandler;
    private final AndroidCredentials androidCredentials;
    private final JwtAuthenticationFilter jwtAuthFilter;
    private final HttpCookieOAuth2AuthorizationRequestRepository cookieAuthorizationRequestRepository;
    private final CustomOAuth2UserService customOAuth2UserService;

    @Value("${webauthn.rp-id:localhost}")
    private String rpId;

    @Value("${webauthn.rp-name:KomornikGPT}")
    private String rpName;

    @Value("${frontend.url}")
    private String frontendUrl;

    static void configureCsrf(CsrfConfigurer<HttpSecurity> csrf) {
        csrf.spa().ignoringRequestMatchers(SecurityConfig::legacyAndroidSessionRequest);
    }

    // Released APKs start or restore sessions before fetching an XSRF cookie.
    // These are the only POSTs they make without a token. Browser requests still require CSRF.
    private static boolean legacyAndroidSessionRequest(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())
                || !"application/json".equals(request.getHeader("Accept"))
                || request.getHeader("Origin") != null
                || request.getHeader("Referer") != null
                || request.getHeader("Sec-Fetch-Site") != null
                || request.getHeader("X-XSRF-TOKEN") != null) {
            return false;
        }
        return switch (request.getRequestURI()) {
            case "/api/auth/login", "/api/auth/refresh", "/api/auth/mobile/exchange" -> true;
            default -> false;
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        var tokenClient = new RestClientAuthorizationCodeTokenResponseClient();
        var oidcUserService = new OidcUserService();
        Set<String> origins = new HashSet<>(Arrays.asList(ALLOWED_ORIGINS));
        origins.addAll(androidCredentials.origins());
        if (StringUtils.hasText(frontendUrl)) {
            origins.add(frontendUrl);
        }

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(SecurityConfig::configureCsrf)
                .webAuthn(webAuthn -> webAuthn
                        .rpId(rpId)
                        .rpName(rpName)
                        .allowedOrigins(origins)
                        .disableDefaultRegistrationPage(true)
                        .withObjectPostProcessor(new ObjectPostProcessor<WebAuthnAuthenticationFilter>() {
                            @Override
                            public <O extends WebAuthnAuthenticationFilter> O postProcess(O filter) {
                                filter.setAuthenticationSuccessHandler(webAuthnAuthenticationSuccessHandler);
                                return filter;
                            }
                        }))
                .securityContext(context -> context
                        .securityContextRepository(new RequestAttributeSecurityContextRepository()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index.html").permitAll()
                        .requestMatchers(STATIC_RESOURCES).permitAll()
                        .requestMatchers(SWAGGER_RESOURCES).permitAll()
                        .requestMatchers(OAUTH_URLS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_API_GET).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_API_POST).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/readiness", "/actuator/info").permitAll()
                        .requestMatchers(expensesWithViewTokenMatcher()).permitAll()
                        .requestMatchers(groupsWithViewTokenMatcher()).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/expenses/group/*").authenticated()
                        .anyRequest().authenticated())
                .oauth2Login(oauth2 -> oauth2
                        .tokenEndpoint(token -> token.accessTokenResponseClient(grant ->
                                SlowOperationTimingFilter.measure("provider_token_exchange", () -> tokenClient.getTokenResponse(grant))))
                        .userInfoEndpoint(info -> info
                                .userService(customOAuth2UserService)
                                .oidcUserService(request -> SlowOperationTimingFilter.measure(
                                        "oidc_profile", () -> oidcUserService.loadUser(request))))
                        .authorizationEndpoint(auth -> auth
                                .authorizationRequestRepository(cookieAuthorizationRequestRepository))
                        .successHandler(oAuth2AuthenticationSuccessHandler)
                        .failureHandler(oAuth2AuthenticationFailureHandler))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .xssProtection(xss -> xss.headerValue(
                                XXssProtectionHeaderWriter.HeaderValue.ENABLED_MODE_BLOCK)))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl(frontendUrl)
                        .invalidateHttpSession(true)
                        .deleteCookies("JWT_TOKEN", "JSESSIONID"))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new SpaWebFilter(), BasicAuthenticationFilter.class)
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(new JwtAuthenticationEntryPoint()));
        return http.build();
    }

    private RequestMatcher expensesWithViewTokenMatcher() {
        return (HttpServletRequest request) -> {
            String uri = request.getRequestURI();
            String method = request.getMethod();
            String viewToken = request.getParameter("viewToken");

            return "GET".equals(method) &&
                    uri.matches("/api/expenses/group/\\d+") &&
                    viewToken != null &&
                    !viewToken.trim().isEmpty();
        };
    }

    private RequestMatcher groupsWithViewTokenMatcher() {
        return (HttpServletRequest request) -> {
            String uri = request.getRequestURI();
            String method = request.getMethod();
            String viewToken = request.getParameter("viewToken");

            return "GET".equals(method) &&
                    uri.matches("/api/groups/\\d+") &&
                    viewToken != null &&
                    !viewToken.trim().isEmpty();
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        List<String> allowedOrigins = Arrays.asList(ALLOWED_ORIGINS);

        configuration.setAllowedOrigins(allowedOrigins);

        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
