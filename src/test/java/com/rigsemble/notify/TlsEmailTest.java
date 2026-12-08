package com.rigsemble.notify;

import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Encrypted sending against local fake servers with throwaway certificates. */
class TlsEmailTest {

    private static final String LOCALHOST = "dns:localhost,ip:127.0.0.1";

    @TempDir
    Path dir;

    private static FakeSmtpServer.Tls serverTls(EmailSettings.Security s) {
        return s == EmailSettings.Security.SSL ? FakeSmtpServer.Tls.IMPLICIT : FakeSmtpServer.Tls.STARTTLS;
    }

    private SmtpEmailSender sender(FakeSmtpServer server, EmailSettings.Security security, TestCerts clientTrusts)
            throws Exception {
        EmailSettings settings = new EmailSettings("localhost", server.port(), "", "",
                "Rigsemble <shop@example.com>", security);
        return new SmtpEmailSender(settings, clientTrusts.trustingFactory());
    }

    @ParameterizedTest
    @EnumSource(value = EmailSettings.Security.class, names = {"SSL", "STARTTLS"})
    void trustedCertificateForLocalhostDelivers(EmailSettings.Security security) throws Exception {
        TestCerts cert = TestCerts.create(dir, "good", LOCALHOST);
        try (FakeSmtpServer server = new FakeSmtpServer(serverTls(security), FakeSmtpServer.Ending.NORMAL,
                cert.serverContext())) {
            assertEquals(EmailStatus.SENT,
                    sender(server, security, cert).send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
            assertEquals(1, server.received());
        }
    }

    @ParameterizedTest
    @EnumSource(value = EmailSettings.Security.class, names = {"SSL", "STARTTLS"})
    void untrustedCertificateIsRefused(EmailSettings.Security security) throws Exception {
        TestCerts serverCert = TestCerts.create(dir, "server", LOCALHOST);
        TestCerts otherCert = TestCerts.create(dir, "other", LOCALHOST);
        try (FakeSmtpServer server = new FakeSmtpServer(serverTls(security), FakeSmtpServer.Ending.NORMAL,
                serverCert.serverContext())) {
            SmtpEmailSender sender = sender(server, security, otherCert);
            IOException e = assertThrows(IOException.class,
                    () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
            assertFalse(e.getMessage().contains("ali@example.com"));
            assertEquals(0, server.received());
        }
    }

    @ParameterizedTest
    @EnumSource(value = EmailSettings.Security.class, names = {"SSL", "STARTTLS"})
    void trustedCertificateForAnotherHostNameIsRefused(EmailSettings.Security security) throws Exception {
        TestCerts cert = TestCerts.create(dir, "wrong-host", "dns:mail.example.org");
        try (FakeSmtpServer server = new FakeSmtpServer(serverTls(security), FakeSmtpServer.Ending.NORMAL,
                cert.serverContext())) {
            SmtpEmailSender sender = sender(server, security, cert);
            assertThrows(IOException.class, () -> sender.send(OrderEmailTest.order(DeliveryMethod.EXPRESS, "Ali")));
            assertEquals(0, server.received());
        }
    }

    @Test
    void allThreeTimeoutsAreTenSeconds() {
        EmailSettings settings = new EmailSettings("localhost", 2525, "", "", "a@example.com",
                EmailSettings.Security.STARTTLS);
        var p = new SmtpEmailSender(settings).properties();
        assertEquals("10000", p.getProperty("mail.smtp.connectiontimeout"));
        assertEquals("10000", p.getProperty("mail.smtp.timeout"));
        assertEquals("10000", p.getProperty("mail.smtp.writetimeout"));
        assertEquals("true", p.getProperty("mail.smtp.ssl.checkserveridentity"));
        assertEquals("true", p.getProperty("mail.smtp.starttls.required"));
    }
}
