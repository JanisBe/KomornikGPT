package com.janis.komornikgpt.user;

import com.janis.komornikgpt.exception.UserAlreadyExistsException;
import com.janis.komornikgpt.mail.EmailService;
import com.janis.komornikgpt.mail.VerificationTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserEmailTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final UserService service = new UserService(users, passwords,
            mock(VerificationTokenRepository.class), mock(EmailService.class));

    @Test
    void registrationAndLoginNormalizeOnlyEmail() {
        CreateUserRequest request = new CreateUserRequest();
        request.setEmail(" Mail@MAIL.pl ");
        request.setUsername("JanK");
        request.setPassword("AbCd123!");
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        User user = service.registerUser(request);

        assertEquals("mail@mail.pl", user.getEmail());
        assertEquals("JanK", user.getUsername());
        verify(passwords).encode("AbCd123!");
        when(users.findByEmail("mail@mail.pl")).thenReturn(Optional.of(user));
        assertSame(user, service.loadUserByUsername("MAIL@MAIL.PL"));
        assertSame(user, service.getUserByEmail("Mail@mail.pl"));
    }

    @Test
    void rejectsDuplicateRegardlessOfCase() {
        CreateUserRequest request = new CreateUserRequest();
        request.setEmail("MAIL@MAIL.PL");
        when(users.existsByEmail("mail@mail.pl")).thenReturn(true);
        assertThrows(UserAlreadyExistsException.class, () -> service.registerUser(request));
    }
}
