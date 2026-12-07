package com.bakeflow.auth.application;

/** Login result. A failure carries no reason: the client always gets the same answer (OQ-33 = No). */
public sealed interface LoginOutcome {

    record Succeeded(IssuedSession session) implements LoginOutcome {}

    record Failed() implements LoginOutcome {}
}
