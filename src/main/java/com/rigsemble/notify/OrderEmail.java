package com.rigsemble.notify;

import com.rigsemble.Money;
import com.rigsemble.order.CheckoutDetails;
import com.rigsemble.order.DeliveryMethod;
import com.rigsemble.order.Order;
import com.rigsemble.order.OrderLine;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

import java.util.Date;

/** Builds the order confirmation: plain text and HTML, both UTF-8. */
public final class OrderEmail {

    static final String TEST_PAYMENT = "Test payment: no money is taken";
    private static final String DIVIDER = "border-bottom:1px solid rgba(128,128,128,0.4);";

    private OrderEmail() {
    }

    /** @param from one address, such as {@code Rigsemble <no-reply@rigsemble.invalid>} */
    public static MimeMessage create(Order order, Session session, String from) throws MessagingException {
        CheckoutDetails d = order.details();
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(from, true));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(d.email(), true));
        message.setSubject("Rigsemble order " + order.number() + " confirmed", "UTF-8");
        message.setSentDate(Date.from(order.createdAt()));

        MimeBodyPart text = new MimeBodyPart();
        text.setText(plainText(order), "UTF-8");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent(html(order), "text/html; charset=UTF-8");
        MimeMultipart alternative = new MimeMultipart("alternative");
        alternative.addBodyPart(text);
        alternative.addBodyPart(html);
        message.setContent(alternative);
        return message;
    }

    static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String deliveryLabel(DeliveryMethod delivery) {
        return delivery.label() + " (" + delivery.note() + ")";
    }

    static String plainText(Order order) {
        CheckoutDetails d = order.details();
        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(d.fullName()).append(",\n\n");
        sb.append("Thanks for your order. Your order number is ").append(order.number()).append(".\n\n");
        sb.append("Your items (Sample prices)\n");
        for (OrderLine line : order.lines()) {
            sb.append("\n").append(line.name()).append(" x ").append(line.quantity()).append("\n");
            for (String part : line.partNames()) {
                sb.append("  - ").append(part).append("\n");
            }
            sb.append("  ").append(Money.format(line.unitPricePkr())).append(" each, ")
                    .append(Money.format(line.totalPkr())).append("\n");
        }
        sb.append("\nSubtotal: ").append(Money.format(order.subtotalPkr())).append("\n");
        sb.append("Delivery: ").append(deliveryLabel(d.delivery())).append("\n");
        if (d.delivery().needsAddress()) {
            sb.append("Deliver to: ").append(d.address()).append(", ").append(d.city()).append("\n");
        }
        sb.append("Delivery fee: ").append(Money.format(order.deliveryFeePkr())).append("\n");
        sb.append("Total: ").append(Money.format(order.totalPkr())).append("\n\n");
        sb.append(TEST_PAYMENT).append(".\n");
        return sb.toString();
    }

    static String html(Order order) {
        CheckoutDetails d = order.details();
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body>");
        sb.append("<div style=\"font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;")
                .append("max-width:560px;margin:0 auto;padding:16px;\">");
        sb.append("<p style=\"font-size:18px;font-weight:bold;margin:0 0 8px 0;\">Hi ")
                .append(dir(d.fullName())).append(",</p>");
        sb.append("<p style=\"margin:0 0 16px 0;\">Thanks for your order. Your order number is <strong>")
                .append(escape(order.number())).append("</strong>.</p>");
        sb.append("<p style=\"margin:0 0 4px 0;font-weight:bold;\">Your items ")
                .append("<span style=\"font-weight:normal;opacity:0.75;\">(Sample prices)</span></p>");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"border-collapse:collapse;\">");
        for (OrderLine line : order.lines()) {
            sb.append("<tr><td style=\"padding:10px 0;").append(DIVIDER).append("\">");
            sb.append("<strong>").append(escape(line.name())).append("</strong> &times; ").append(line.quantity());
            sb.append("<div style=\"opacity:0.8;font-size:13px;\">");
            for (int i = 0; i < line.partNames().size(); i++) {
                if (i > 0) {
                    sb.append("<br>");
                }
                sb.append(escape(line.partNames().get(i)));
            }
            sb.append("</div></td><td align=\"right\" valign=\"top\" style=\"padding:10px 0;white-space:nowrap;")
                    .append(DIVIDER).append("\">").append(escape(Money.format(line.totalPkr())));
            if (line.quantity() > 1) {
                sb.append("<div style=\"opacity:0.8;font-size:13px;\">")
                        .append(escape(Money.format(line.unitPricePkr()))).append(" each</div>");
            }
            sb.append("</td></tr>");
        }
        sb.append(row("Subtotal", escape(Money.format(order.subtotalPkr())), false));
        sb.append(row("Delivery fee", escape(Money.format(order.deliveryFeePkr())), false));
        sb.append(row("Total", escape(Money.format(order.totalPkr())), true));
        sb.append("</table>");
        sb.append("<p style=\"margin:16px 0 0 0;\"><strong>Delivery:</strong> ")
                .append(escape(deliveryLabel(d.delivery()))).append("</p>");
        if (d.delivery().needsAddress()) {
            sb.append("<p style=\"margin:4px 0 0 0;\"><strong>Deliver to:</strong> ")
                    .append(dir(d.address())).append(", ").append(dir(d.city())).append("</p>");
        }
        sb.append("<p style=\"margin:16px 0 0 0;font-size:13px;opacity:0.8;\">").append(TEST_PAYMENT)
                .append(".</p>");
        sb.append("</div></body></html>");
        return sb.toString();
    }

    private static String dir(String customerText) {
        return "<span dir=\"auto\">" + escape(customerText) + "</span>";
    }

    private static String row(String label, String value, boolean bold) {
        String weight = bold ? "font-weight:bold;font-size:17px;" : "";
        return "<tr><td style=\"padding:8px 0;" + weight + "\">" + label
                + "</td><td align=\"right\" style=\"padding:8px 0;white-space:nowrap;" + weight + "\">"
                + value + "</td></tr>";
    }
}
