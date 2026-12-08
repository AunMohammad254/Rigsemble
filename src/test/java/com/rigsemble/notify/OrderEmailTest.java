package com.rigsemble.notify;

import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.EmailStatus;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import com.rigsemble.order.OrderStatus;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderEmailTest {

    static final String NAME = "<b>Ali & عائشہ";
    static final String FROM = "Rigsemble <no-reply@rigsemble.invalid>";
    private final Session session = Session.getInstance(new Properties());

    static Order order(DeliveryMethod delivery, String name) {
        CheckoutDetails d = new CheckoutDetails(name, "ali@example.com", "03001234567", delivery,
                "House 5 <Street> & \"Co\"", "Lahore");
        List<OrderLine> lines = List.of(
                new OrderLine("Vanguard", List.of("Ryzen 5 7600", "RTX 4060 8GB"), 250_000, 2),
                new OrderLine("Starter", List.of("Core i3-12100"), 90_000, 1));
        return new Order(1, d, lines, delivery.feePkr(), OrderStatus.PAID, EmailStatus.NOT_SENT,
                Instant.parse("2026-12-07T10:00:00Z"));
    }

    private MimeMessage create(Order o) throws Exception {
        MimeMessage m = OrderEmail.create(o, session, FROM);
        m.saveChanges();
        return m;
    }

    private static void collect(Part p, String type, StringBuilder out) throws Exception {
        if (p.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) p.getContent();
            for (int i = 0; i < mp.getCount(); i++) {
                collect(mp.getBodyPart(i), type, out);
            }
        } else if (p.isMimeType(type)) {
            out.append(p.getContent());
        }
    }

    private static String body(MimeMessage m, String type) throws Exception {
        StringBuilder sb = new StringBuilder();
        collect(m, type, sb);
        return sb.toString();
    }

    @Test
    void subjectHasOnlyTheOrderNumber() throws Exception {
        MimeMessage m = create(order(DeliveryMethod.EXPRESS, NAME));
        assertEquals("Rigsemble order RS-000001 confirmed", m.getSubject());
        assertEquals(1, m.getAllRecipients().length);
        assertEquals("ali@example.com", m.getAllRecipients()[0].toString());
        assertEquals(1, m.getFrom().length);
    }

    @Test
    void bothVersionsHaveTheOrderDetails() throws Exception {
        MimeMessage m = create(order(DeliveryMethod.EXPRESS, NAME));
        for (String type : List.of("text/plain", "text/html")) {
            String b = body(m, type);
            assertFalse(b.isEmpty(), type);
            for (String s : List.of("RS-000001", "Vanguard", "Ryzen 5 7600", "RTX 4060 8GB", "Core i3-12100",
                    "PKR 250,000", "PKR 500,000", "PKR 90,000", "Express", "PKR 1,500", "PKR 591,500",
                    "Sample prices", "Test payment: no money is taken", "Lahore")) {
                assertTrue(b.contains(s), type + " should contain " + s);
            }
            assertTrue(b.contains("2"), type);
        }
    }

    @Test
    void nameIsExactInPlainTextAndEscapedInHtml() throws Exception {
        MimeMessage m = create(order(DeliveryMethod.EXPRESS, NAME));
        assertTrue(body(m, "text/plain").contains("Hi " + NAME + ","));
        String html = body(m, "text/html");
        assertTrue(html.contains("&lt;b&gt;Ali &amp; عائشہ"));
        assertFalse(html.contains("<b>Ali"));
        assertTrue(html.contains("dir=\"auto\""));
        assertTrue(html.contains("House 5 &lt;Street&gt; &amp; &quot;Co&quot;"));
    }

    @Test
    void escapeCoversAllFiveCharacters() {
        assertEquals("&amp;&lt;&gt;&quot;&#39;", OrderEmail.escape("&<>\"'"));
    }

    @Test
    void htmlIsSelfContainedAndThemeNeutral() throws Exception {
        String html = body(create(order(DeliveryMethod.STANDARD, "Ali")), "text/html").toLowerCase();
        for (String bad : List.of("<script", "<img", "<link", "<style", "http://", "https://", "url(", "@import",
                "background:", "background-color", "color:#", "color:white", "color:black")) {
            assertFalse(html.contains(bad), "html must not contain " + bad);
        }
    }

    @Test
    void pickupHasNoAddressAndDeliveryHasOne() throws Exception {
        MimeMessage pickup = create(order(DeliveryMethod.PICKUP, "Ali"));
        String text = body(pickup, "text/plain");
        assertTrue(text.contains("Store pickup"));
        assertFalse(text.contains("House 5"));
        MimeMessage std = create(order(DeliveryMethod.STANDARD, "Ali"));
        assertTrue(body(std, "text/plain").contains("House 5 <Street> & \"Co\""));
    }

    @Test
    void messageIsUtf8() throws Exception {
        MimeMessage m = create(order(DeliveryMethod.EXPRESS, NAME));
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        m.writeTo(out);
        String raw = out.toString(java.nio.charset.StandardCharsets.US_ASCII).toLowerCase();
        assertTrue(raw.contains("charset=utf-8"));
    }

    @Test
    void badRecipientIsRefusedNotSplit() {
        CheckoutDetails d = new CheckoutDetails("Ali", "a@example.com, b@example.com", "03001234567",
                DeliveryMethod.PICKUP, "", "");
        Order o = new Order(1, d, List.of(new OrderLine("X", List.of("p"), 1, 1)), 0, OrderStatus.PAID,
                EmailStatus.NOT_SENT, Instant.now());
        assertThrows(jakarta.mail.MessagingException.class, () -> OrderEmail.create(o, session, FROM));
    }
}
