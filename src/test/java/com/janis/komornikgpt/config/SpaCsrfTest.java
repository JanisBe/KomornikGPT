package com.janis.komornikgpt.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(SpaCsrfTest.TestConfig.class)
class SpaCsrfTest {
    private MockMvc mvc;

    @BeforeEach
    void setup(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void acceptsAngularCookieAndHeaderPair() throws Exception {
        var response = mvc.perform(get("/api/auth/user")).andExpect(status().isOk())
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false)).andReturn().getResponse();
        var token = response.getCookie("XSRF-TOKEN");
        assertNotNull(token);
        mvc.perform(post("/api/auth/refresh").cookie(token)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/refresh").cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/login", "/api/auth/mobile/exchange", "/api/auth/refresh"})
    void limitsLegacySessionExceptionToNonBrowserRequests(String path) throws Exception {
        mvc.perform(post(path).accept("application/json")).andExpect(status().isOk());
        for (String header : new String[]{"Origin", "Referer", "Sec-Fetch-Site", "X-XSRF-TOKEN"}) {
            mvc.perform(post(path).accept("application/json").header(header, "unexpected"))
                    .andExpect(status().isForbidden());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/users/register", "/webauthn/register", "/webauthn/register/options",
            "/webauthn/authenticate/options", "/login/webauthn", "/api/expenses"})
    void requiresTokenOnOtherEndpoints(String path) throws Exception {
        mvc.perform(post(path).accept("application/json")).andExpect(status().isForbidden());
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    static class TestConfig {
        @Bean
        SecurityFilterChain testChain(HttpSecurity http) {
            return http.csrf(SecurityConfig::configureCsrf)
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
        }

        @Bean
        Endpoint endpoint() {
            return new Endpoint();
        }
    }

    @RestController
    static class Endpoint {
        @RequestMapping("/**")
        void handle() {
            // No business logic. Only the security filter chain is under test.
        }
    }
}
