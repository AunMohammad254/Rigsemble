package com.rigsemble.notify;

import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/** Sends an order's confirmation email. Blocking, so never call it on the JavaFX thread. */
public interface EmailSender {

    /** @return {@code SENT} or {@code SAVED_TO_OUTBOX} @throws IOException if it couldn't be sent or saved */
    EmailStatus send(Order order) throws IOException;

    /** SMTP when settings exist, otherwise saves {@code .eml} files in {@code outboxDir}. */
    static EmailSender from(Optional<EmailSettings> settings, Path outboxDir) {
        return settings.<EmailSender>map(SmtpEmailSender::new).orElseGet(() -> new OutboxEmailSender(outboxDir));
    }
}
