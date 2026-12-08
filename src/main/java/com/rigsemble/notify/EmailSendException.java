package com.rigsemble.notify;

import java.io.IOException;

/**
 * An email couldn't be sent or saved. The message is written by a sender and never holds a customer's details, a
 * password or a file path, so it is safe to log. Any other IOException is not trusted that way.
 */
public final class EmailSendException extends IOException {

    public EmailSendException(String message) {
        super(message);
    }
}
