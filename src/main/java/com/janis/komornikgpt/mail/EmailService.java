package com.janis.komornikgpt.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@Log4j2
public class EmailService {
    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    private final String frontendUrl;

    public EmailService(JavaMailSender mailSender, @Autowired Environment env, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.frontendUrl = env.getProperty("frontend.url");
    }

    private void sendWithTlsRetry(MimeMessage message) {
        for (int attempt = 1; ; attempt++) {
            try {
                mailSender.send(message);
                return;
            } catch (MailSendException failure) {
                // Retry only before SMTP submission. A later disconnect may mean delivery succeeded.
                if (attempt >= 3 || !(failure.getCause() instanceof MessagingException tls)
                        || !"Could not convert socket to TLS".equals(tls.getMessage())
                        || !(tls.getCause() instanceof java.net.SocketException)) {
                    throw failure;
                }
                log.warn("SMTP STARTTLS connection interrupted, retrying (attempt {}/3)", attempt + 1);
                try {
                    Thread.sleep(1000L * attempt);
                } catch (InterruptedException _) {
                    Thread.currentThread().interrupt();
                    throw failure;
                }
            }
        }
    }

    @Async
    public void sendVerificationEmail(String email, String token, String username) {
        sendNotification(email, "Potwierdź adres e-mail", "Witaj w Komorniku!",
                "Potwierdź adres e-mail, aby aktywować konto „" + username + "”.",
                "Aktywuj konto", "/confirm-email?token=" + token,
                "Link jest ważny przez 24 godziny. Jeśli nie zakładasz konta, zignoruj tę wiadomość.");
    }

    @Async
    public void sendPasswordResetEmail(String email, String token) {
        sendNotification(email, "Zmiana hasła", "Ustaw nowe hasło",
                "Otrzymaliśmy prośbę o zmianę hasła do Twojego konta w Komorniku.",
                "Zmień hasło", "/reset-password?token=" + token,
                "Link jest ważny przez 24 godziny. Jeśli to nie Twoja prośba, zignoruj tę wiadomość. Hasło pozostanie bez zmian.");
    }

    @Async
    public void sendSetPasswordEmail(String email, String token) {
        sendNotification(email, "Ustaw hasło", "Ustaw hasło do konta",
                "Wybierz hasło, aby dokończyć konfigurację konta w Komorniku.",
                "Ustaw hasło", "/set-password?token=" + token,
                "Jeśli nie zakładasz konta, zignoruj tę wiadomość.");
    }

    @Async
    public void sendGroupInvitationEmail(String toEmail, String groupName, String creatorName, Long groupId) {
        sendNotification(toEmail, "Zaproszenie do grupy", groupName,
                creatorName + " zaprasza Cię do grupy. Możesz już przeglądać wspólne wydatki i rozliczenia.",
                "Otwórz grupę", "/groups/" + groupId,
                "Zaloguj się na konto powiązane z tym adresem e-mail.");
    }

    @Async
    public void sendGroupInvitationAndSetPasswordEmail(String toEmail, String groupName, String creatorName, String token) {
        sendNotification(toEmail, "Zaproszenie do grupy", groupName,
                creatorName + " zaprasza Cię do grupy. Ustaw hasło, aby uzyskać dostęp do wspólnych wydatków.",
                "Ustaw hasło", "/set-password?token=" + token,
                "Link jest ważny przez 48 godzin. Jeśli nie rozpoznajesz zaproszenia, zignoruj tę wiadomość.");
    }

    private void sendNotification(String email, String subject, String heading, String body,
                                  String action, String path, String note) {
        String link = frontendUrl + path;
        Context context = new Context();
        context.setVariable("subject", subject);
        context.setVariable("heading", heading);
        context.setVariable("body", body);
        context.setVariable("action", action);
        context.setVariable("link", link);
        context.setVariable("note", note);

        String plain = "%s\n%s\n\n%s\n\n%s: %s\n\n%s".formatted(subject, heading, body, action, link, note);
        sendBrandedEmail(email, "Komornik · " + subject, plain, context);
    }

    @Async
    public void sendSimpleEmail(String to, String subject, String content) {
        Context context = new Context();
        context.setVariable("subject", subject);
        context.setVariable("heading", subject);
        context.setVariable("body", subject.equals(content) ? null : content);
        sendBrandedEmail(to, subject, content, context);
    }

    private void sendBrandedEmail(String to, String subject, String plain, Context context) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_RELATED, "UTF-8");
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(plain, templateEngine.process("notification", context));
            helper.addInline("komornik@komornik.uno", new ClassPathResource("templates/komornik.png"), "image/png");
            sendWithTlsRetry(message);
        } catch (MessagingException ex) {
            log.error("Failed to prepare notification: {}", ex.getMessage());
        }
    }
}
