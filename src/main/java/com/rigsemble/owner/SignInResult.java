package com.rigsemble.owner;

/** The answer to a try to sign in. {@code waitSeconds} is above 0 only for WAIT. */
public record SignInResult(Outcome outcome, long waitSeconds) {

    public enum Outcome { OK, WRONG, WAIT }
}
