package com.janis.komornikgpt.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.net.SocketException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private final EmailService service = new EmailService(sender,
            new MockEnvironment().withProperty("frontend.url", "https://example.org"), engine());

    EmailServiceTest() {
        when(sender.createMimeMessage()).thenReturn(message);
    }

    private static SpringTemplateEngine engine() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    @Test
    void existingMemberGetsEscapedGroupHeading() throws Exception {
        service.sendGroupInvitationEmail("test@example.org", "Łódź & <b>Hel</b>", "trener", 4L);
        assertNotification("/groups/4", "Otwórz grupę", "trener zaprasza", "Łódź &amp; &lt;b&gt;Hel&lt;/b&gt;");
    }

    @Test
    void newMemberGetsPasswordSetup() throws Exception {
        service.sendGroupInvitationAndSetPasswordEmail("test@example.org", "Wakacje", "Jan", "abc");
        assertNotification("/set-password?token=abc", "Ustaw hasło", "Wakacje", "Jan zaprasza", "48 godzin");
    }

    @Test
    void verificationIncludesUsername() throws Exception {
        service.sendVerificationEmail("test@example.org", "abc", "Łukasz");
        assertNotification("/confirm-email?token=abc", "Aktywuj konto", "Łukasz", "24 godziny");
    }

    @Test
    void resetOpensResetForm() throws Exception {
        service.sendPasswordResetEmail("test@example.org", "abc");
        assertNotification("/reset-password?token=abc", "Zmień hasło", "24 godziny");
    }

    @Test
    void passwordSetupOpensFrontend() throws Exception {
        service.sendSetPasswordEmail("test@example.org", "abc");
        assertNotification("/set-password?token=abc", "Ustaw hasło", "konfigurację");
    }

    private void assertNotification(String path, String action, String... details) throws Exception {
        String link = "https://example.org" + path;
        Multipart alternatives = brandedAlternatives();
        assertThat((String) alternatives.getBodyPart(0).getContent()).contains(action, link);
        String html = (String) alternatives.getBodyPart(1).getContent();
        assertThat(html).contains(details).contains(">" + action + "</a>", "href=\"" + link + "\"")
                .doesNotContain("th:text", "th:href", "${", "<b>Hel</b>");
    }

    @Test
    void startupEmailIncludesIconWithoutAction() throws Exception {
        service.sendSimpleEmail("test@example.org", "Komornik uruchomiony", "Komornik uruchomiony");
        Multipart alternatives = brandedAlternatives();
        assertThat((String) alternatives.getBodyPart(1).getContent())
                .contains("Komornik uruchomiony").doesNotContain("href=", "Jeśli przycisk");
    }

    private Multipart brandedAlternatives() throws Exception {
        verify(sender).send(message);
        message.saveChanges();
        assertThat(message.isMimeType("multipart/related")).isTrue();
        Multipart related = (Multipart) message.getContent();
        Part icon = related.getBodyPart(1);
        assertThat(icon.getDisposition()).isEqualTo(Part.INLINE);
        assertThat(icon.isMimeType("image/png")).isTrue();
        assertThat(icon.getHeader("Content-ID")).containsExactly("<komornik@komornik.uno>");
        try (var stream = icon.getInputStream()) {
            assertThat(stream.readNBytes(4)).containsExactly(137, 80, 78, 71);
        }
        Multipart alternatives = (Multipart) related.getBodyPart(0).getContent();
        assertThat((String) alternatives.getBodyPart(1).getContent()).contains("src=\"cid:komornik@komornik.uno\"");
        return alternatives;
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
