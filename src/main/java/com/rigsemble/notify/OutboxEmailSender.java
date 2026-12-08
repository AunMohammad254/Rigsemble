package com.rigsemble.notify;

import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Properties;

/** Saves the email as {@code RS-000001.eml} when no mail account is set up. */
final class OutboxEmailSender implements EmailSender {

    static final String FROM = "Rigsemble <no-reply@rigsemble.invalid>";

    private final Path dir;

    OutboxEmailSender(Path dir) {
        this.dir = Objects.requireNonNull(dir, "dir");
    }

    @Override
    public EmailStatus send(Order order) throws IOException {
        Path temp = null;
        try {
            MimeMessage message = OrderEmail.create(order, Session.getInstance(new Properties()), FROM);
            Files.createDirectories(dir);
            temp = Files.createTempFile(dir, "outbox-", ".tmp");
            try (OutputStream out = Files.newOutputStream(temp)) {
                message.writeTo(out);
            }
            Path target = dir.resolve(order.number() + ".eml");
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temp = null;
            return EmailStatus.SAVED_TO_OUTBOX;
        } catch (IOException e) {
            // A file's error text holds paths, so only the kind of failure is kept.
            throw new EmailSendException("Couldn't save the email to the outbox (" + e.getClass().getSimpleName() + ")");
        } catch (MessagingException e) {
            throw new EmailSendException("Couldn't build the confirmation email");
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // nothing more to do
                }
            }
        }
    }
}
