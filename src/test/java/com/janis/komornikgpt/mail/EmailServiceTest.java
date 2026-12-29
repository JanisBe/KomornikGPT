package com.janis.komornikgpt.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.thymeleaf.TemplateEngine;

import java.net.SocketException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private final EmailService service = new EmailService(sender, new MockEnvironment(), mock(TemplateEngine.class));

    EmailServiceTest() {
        when(sender.createMimeMessage()).thenReturn(message);
    }

    @Test
    void retriesInterruptedStartTls() {
        var tls = new MessagingException("Could not convert socket to TLS", new SocketException("Broken pipe"));
        doThrow(new MailSendException("Connection failed", tls)).doNothing().when(sender).send(message);
        service.sendSimpleEmail("test@example.org", "test", "body");
        verify(sender, times(2)).send(message);
    }

    @Test
    void doesNotRetryAfterPossibleDelivery() {
        doThrow(new MailSendException("Failed to close", new SocketException("Broken pipe"))).when(sender).send(message);
        assertThrows(MailSendException.class, () -> service.sendSimpleEmail("test@example.org", "test", "body"));
        verify(sender).send(message);
    }
}
