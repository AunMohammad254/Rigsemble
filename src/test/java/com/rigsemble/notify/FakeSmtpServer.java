package com.rigsemble.notify;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** A tiny local SMTP server for tests: optional implicit TLS or STARTTLS, and misbehaviour around QUIT. */
final class FakeSmtpServer implements AutoCloseable {

    enum Tls { NONE, IMPLICIT, STARTTLS }

    /** What the server does once the message is accepted. */
    enum Ending { NORMAL, DROP_ON_QUIT, RUBBISH_ON_QUIT }

    private final ServerSocket server;
    private final Tls tls;
    private final Ending ending;
    private final SSLContext context;
    private final AtomicInteger received = new AtomicInteger();
    private final Thread thread;

    FakeSmtpServer(Tls tls, Ending ending, SSLContext context) throws IOException {
        this.server = new ServerSocket(0);
        this.tls = tls;
        this.ending = ending;
        this.context = context;
        this.thread = new Thread(this::run, "fake-smtp");
        thread.setDaemon(true);
        thread.start();
    }

    int port() {
        return server.getLocalPort();
    }

    /** Messages accepted completely. */
    int received() {
        return received.get();
    }

    private void run() {
        while (!server.isClosed()) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(10_000);
                handle(s);
            } catch (IOException | RuntimeException e) {
                // a client that gives up, or a refused handshake, is expected in tests
            }
        }
    }

    private SSLSocket upgrade(Socket plain) throws IOException {
        SSLSocket ssl = (SSLSocket) context.getSocketFactory().createSocket(plain, null, plain.getPort(), true);
        ssl.setUseClientMode(false);
        ssl.startHandshake();
        return ssl;
    }

    private void handle(Socket initial) throws IOException {
        Socket s = tls == Tls.IMPLICIT ? upgrade(initial) : initial;
        BufferedReader in = reader(s);
        OutputStream out = s.getOutputStream();
        boolean encrypted = tls == Tls.IMPLICIT;
        reply(out, "220 localhost ready");
        String line;
        while ((line = in.readLine()) != null) {
            String cmd = line.toUpperCase();
            if (cmd.startsWith("EHLO")) {
                reply(out, "250-localhost");
                if (tls == Tls.STARTTLS && !encrypted) {
                    reply(out, "250-STARTTLS");
                }
                reply(out, "250 8BITMIME");
            } else if (cmd.startsWith("STARTTLS") && tls == Tls.STARTTLS && !encrypted) {
                reply(out, "220 go ahead");
                s = upgrade(s);
                in = reader(s);
                out = s.getOutputStream();
                encrypted = true;
            } else if (cmd.startsWith("MAIL") || cmd.startsWith("RCPT") || cmd.startsWith("RSET")) {
                reply(out, "250 OK");
            } else if (cmd.startsWith("DATA")) {
                reply(out, "354 end with a dot");
                while ((line = in.readLine()) != null && !line.equals(".")) {
                    // discard the message body
                }
                received.incrementAndGet();
                reply(out, "250 queued");
            } else if (cmd.startsWith("QUIT")) {
                if (ending == Ending.DROP_ON_QUIT) {
                    initial.setSoLinger(true, 0); // reset the connection without answering
                    return;
                }
                reply(out, ending == Ending.RUBBISH_ON_QUIT ? "garbage not a reply" : "221 bye");
                return;
            } else {
                reply(out, "500 unknown");
            }
        }
    }

    private static BufferedReader reader(Socket s) throws IOException {
        return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
    }

    private static void reply(OutputStream out, String text) throws IOException {
        out.write((text + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
