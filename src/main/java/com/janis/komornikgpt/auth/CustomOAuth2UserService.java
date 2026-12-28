package com.janis.komornikgpt.auth;

import com.janis.komornikgpt.user.Role;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.*;

import static com.janis.komornikgpt.config.SlowOperationTimingFilter.measure;

@Service
@Slf4j
public class CustomOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {
    private static final String NAME_ATTRIBUTE = "name";
    private static final String SURNAME_ATTRIBUTE = "surname";
    private static final String EMAIL_KEY = "email";
    private final UserRepository userRepository;
    private final GitHubEmailFetcher emailFetcher;
    private final PasswordEncoder passwordEncoder;
    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate = new DefaultOAuth2UserService();

    public CustomOAuth2UserService(UserRepository userRepository, GitHubEmailFetcher emailFetcher, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.emailFetcher = emailFetcher;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        OAuth2User oauth2User = measure("provider_profile", () -> delegate.loadUser(userRequest));

        String primaryEmailAddress = measure("provider_email_resolution", () -> extractPrimaryEmailAddress(
                oauth2User,
                userRequest.getAccessToken().getTokenValue()));

        if (primaryEmailAddress == null) {
            log.error("Email not found from OAuth2 provider");
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_found"), "Email not found from OAuth2 provider");
        }
        String firstName;
        String lastName;
        Map<String, Object> attributes = new HashMap<>(oauth2User.getAttributes());
        switch (registrationId.toLowerCase(Locale.ROOT)) {
            case "google" -> {
                firstName = (String) attributes.get("given_name");
                lastName = (String) attributes.get("family_name");
            }
            case "facebook" -> {
                String fbName = (String) attributes.get("name");
                if (fbName != null && fbName.contains(" ")) {
                    String[] fbParts = fbName.trim().split(" ");
                    lastName = fbParts[fbParts.length - 1];
                    firstName = String.join(" ", Arrays.copyOf(fbParts, fbParts.length - 1));
                } else {
                    firstName = fbName;
                    lastName = "";
                }
            }
            case "github" -> {
                String fullName = (String) attributes.get("name");
                if (fullName != null && fullName.contains(" ")) {
                    String[] parts = fullName.split(" ", 2);
                    firstName = parts[0];
                    lastName = parts[1];
                } else {
                    firstName = fullName;
                    lastName = "";
                }
            }
            default -> {
                firstName = "Unknown";
                lastName = "User";
            }
        }
        attributes.put(EMAIL_KEY, primaryEmailAddress);
        attributes.put(NAME_ATTRIBUTE, firstName);
        attributes.put(SURNAME_ATTRIBUTE, lastName);
        OAuth2User oAuth2User = new DefaultOAuth2User(
                oauth2User.getAuthorities(),
                attributes,
                NAME_ATTRIBUTE);
        measure("local_account", () -> findOrCreateUser(primaryEmailAddress, firstName, lastName));
        return oAuth2User;
    }

    private String extractPrimaryEmailAddress(
            OAuth2User oauth2User,
            String token) {
        String primaryEmailAddress = oauth2User.getAttribute(EMAIL_KEY);

        if (!(primaryEmailAddress == null || primaryEmailAddress.isBlank())) {
            return primaryEmailAddress;
        }

        return emailFetcher.fetchPrimaryEmailAddress(token);
    }

    User findOrCreateUser(String email, String firstName, String lastName) {
        Optional<User> userOptional = measure("account_lookup", () -> userRepository.findByEmail(email));
        if (userOptional.isPresent()) {
            return userOptional.get();
        }
        User user = new User();
        user.setName(firstName);
        user.setSurname(lastName);
        user.setEmail(email);

        user.setUsername(generateUsername(email));
        user.setPassword(measure("account_password_hash", () -> passwordEncoder.encode(UUID.randomUUID().toString())));
        user.setEnabled(true);
        user.setRequiresPasswordSetup(true);
        user.setRole(Role.USER);
        try {
            return measure("account_insert", () -> userRepository.save(user));
        } catch (DataIntegrityViolationException exception) {
            return measure("account_lookup_after_conflict", () -> userRepository.findByEmail(email))
                    .orElseThrow(() -> exception);
        }
    }

    private String generateUsername(String email) {
        return email.substring(0, email.indexOf('@')) + UUID.randomUUID().toString().substring(0, 8);
    }
}
