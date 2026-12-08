package com.rigsemble.notify;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailSenderTest {

    @TempDir
    Path dir;

    private GreenMail mail;

    @BeforeEach
    void start() {
        mail = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        mail.start();
    }

    @AfterEach
    void stop() {
        mail.stop();
    }

    private EmailSettings settings(int port, EmailSettings.Security security) {
        return new EmailSettings("127.0.0.1", port, "", "", "Rigsemble <shop@example.com>", security);
    }

    @Test
    void sendsOneMessageOverSmtp() throws Exception {
        EmailSender sender = EmailSender.from(
                Optional.of(settings(mail.getSmtp().getPort(), EmailSettings.Security.NONE)), dir);
        assertEquals(EmailStatus.SENT, sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, OrderEmailTest.NAME)));
        MimeMessage[] got = mail.getReceivedMessages();
        assertEquals(1, got.length);
        assertEquals("Rigsemble order RS-000001 confirmed", got[0].getSubject());
        assertEquals("ali@example.com", got[0].getAllRecipients()[0].toString());
        assertFalse(Files.exists(dir.resolve("RS-000001.eml")));
    }

    @Test
    void closedPortThrowsIoException() throws Exception {
        int closed;
        try (ServerSocket s = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            closed = s.getLocalPort();
        }
        EmailSender sender = EmailSender.from(Optional.of(settings(closed, EmailSettings.Security.NONE)), dir);
        assertThrows(IOException.class, () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
    }

    @Test
    void starttlsRefusesAServerWithoutStarttls() {
        EmailSender sender = EmailSender.from(
                Optional.of(settings(mail.getSmtp().getPort(), EmailSettings.Security.STARTTLS)), dir);
        IOException e = assertThrows(IOException.class,
                () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
        assertFalse(e.getMessage().contains("ali@example.com"));
        assertEquals(0, mail.getReceivedMessages().length, "nothing may be sent unencrypted");
    }

    @Test
    void implicitTlsRefusesAServerThatIsNotTls() {
        EmailSender sender = EmailSender.from(
                Optional.of(settings(mail.getSmtp().getPort(), EmailSettings.Security.SSL)), dir);
        assertThrows(IOException.class, () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
        assertEquals(0, mail.getReceivedMessages().length);
    }

    @Test
    void outboxWritesAnEmlFileAndReplacesAnOldOne() throws Exception {
        Path outbox = dir.resolve("deep/outbox");
        EmailSender sender = EmailSender.from(Optional.empty(), outbox);
        assertEquals(EmailStatus.SAVED_TO_OUTBOX, sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
        Path file = outbox.resolve("RS-000001.eml");
        assertTrue(Files.isRegularFile(file));
        String first = Files.readString(file, StandardCharsets.ISO_8859_1);
        assertTrue(first.contains("Subject: Rigsemble order RS-000001 confirmed"));
        assertTrue(first.contains("From: Rigsemble <no-reply@rigsemble.invalid>"));

        sender.send(OrderEmailTest.order(DeliveryMethod.PICKUP, "Sara"));
        try (var files = Files.list(outbox)) {
            assertEquals(1, files.count(), "no temp files left behind");
        }
        assertTrue(Files.size(file) > 0);
    }

    @Test
    void outboxFailureIsAnIoException() throws Exception {
        Path blocker = Files.writeString(dir.resolve("file"), "x");
        EmailSender sender = EmailSender.from(Optional.empty(), blocker.resolve("outbox"));
        assertThrows(IOException.class, () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
    }

    @Test
    void outboxFailureTextHasNoPathsOrCustomerDetails() throws Exception {
        Path blocker = Files.writeString(dir.resolve("file"), "x");
        EmailSender sender = EmailSender.from(Optional.empty(), blocker.resolve("outbox"));
        IOException e = assertThrows(EmailSendException.class,
                () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
        assertFalse(e.getMessage().contains(dir.toString()) || e.getMessage().contains("file")
                || e.getMessage().contains("Ali") || e.getMessage().contains("RS-"), e.getMessage());
    }

    private void assertSentDespiteEnding(FakeSmtpServer.Ending ending) throws Exception {
        try (FakeSmtpServer server = new FakeSmtpServer(FakeSmtpServer.Tls.NONE, ending, null)) {
            EmailSender sender = EmailSender.from(
                    Optional.of(settings(server.port(), EmailSettings.Security.NONE)), dir);
            assertEquals(EmailStatus.SENT, sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
            assertEquals(1, server.received());
        }
    }

    @Test
    void acceptedMessageIsSentEvenIfTheServerDropsTheConnection() throws Exception {
        assertSentDespiteEnding(FakeSmtpServer.Ending.DROP_ON_QUIT);
    }

    @Test
    void acceptedMessageIsSentEvenIfQuitGetsRubbish() throws Exception {
        assertSentDespiteEnding(FakeSmtpServer.Ending.RUBBISH_ON_QUIT);
    }
}
