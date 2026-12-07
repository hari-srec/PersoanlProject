package com.bakeflow.auth;

/** Result of a change that may revoke sessions (role change, deactivation). */
public record StaffAccountChange(StaffAccountView account, int sessionsRevoked) {}
