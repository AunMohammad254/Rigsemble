package com.rigsemble.notify;

import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.MimeMessage;

import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.util.Objects;
import java.util.Properties;

/**
 * Sends over SMTP. Connection and read timeouts are 10 seconds and the server's certificate and name are
 * always checked. Errors never carry the password or the customer's details.
 */
final class SmtpEmailSender implements EmailSender {

    private static final String TIMEOUT_MS = "10000";

    private final EmailSettings settings;
    private final SSLSocketFactory testSocketFactory;

    SmtpEmailSender(EmailSettings settings) {
        this(settings, null);
    }

    /** For tests only: a socket factory trusting a test certificate. Production passes none. */
    SmtpEmailSender(EmailSettings settings, SSLSocketFactory testSocketFactory) {
        this.testSocketFactory = testSocketFactory;
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    @Override
    public EmailStatus send(Order order) throws IOException {
        Session session = Session.getInstance(properties());
        try {
            MimeMessage message = OrderEmail.create(order, session, settings.from());
            message.saveChanges();
            boolean login = !settings.username().isEmpty();
            Transport transport = session.getTransport("smtp");
            try {
                transport.connect(settings.host(), settings.port(),
                        login ? settings.username() : null, login ? settings.password() : null);
                transport.sendMessage(message, message.getAllRecipients());
            } finally {
                closeQuietly(transport);
            }
            return EmailStatus.SENT;
        } catch (AuthenticationFailedException e) {
            throw new EmailSendException("The mail server refused the sign-in");
        } catch (MessagingException e) {
            throw new EmailSendException("Couldn't send the confirmation email (" + e.getClass().getSimpleName() + ")");
        } catch (RuntimeException e) {
            // the library text can contain the recipient's address, so say nothing about it
            throw new EmailSendException("Couldn't send the confirmation email");
        }
    }

    /** Once the server has accepted the message, a failure to say goodbye must not look like a failed send. */
    private static void closeQuietly(Transport transport) {
        try {
            transport.close();
        } catch (MessagingException | RuntimeException ignored) {
            // the message was already accepted or the send already failed
        }
    }

    Properties properties() {
        Properties p = new Properties();
        p.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
        p.put("mail.smtp.timeout", TIMEOUT_MS);
        p.put("mail.smtp.writetimeout", TIMEOUT_MS);
        p.put("mail.smtp.auth", String.valueOf(!settings.username().isEmpty()));
        switch (settings.security()) {
            case SSL -> {
                p.put("mail.smtp.ssl.enable", "true");
                p.put("mail.smtp.ssl.checkserveridentity", "true");
                p.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            }
            case STARTTLS -> {
                p.put("mail.smtp.starttls.enable", "true");
                p.put("mail.smtp.starttls.required", "true");
                p.put("mail.smtp.ssl.checkserveridentity", "true");
                p.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            }
            case NONE -> {
                p.put("mail.smtp.starttls.enable", "false");
                p.put("mail.smtp.ssl.enable", "false");
            }
        }
        if (testSocketFactory != null) {
            p.put("mail.smtp.ssl.socketFactory", testSocketFactory);
        }
        return p;
    }
}
