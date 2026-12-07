package com.bakeflow.shared.security;

import org.springframework.stereotype.Component;

/**
 * TEMPORARY (until module 3.1): there is no login yet, so every change is attributed to {@code SYSTEM}.
 *
 * <p>TODO(3.1): replace with an implementation that reads the authenticated staff user or customer from the
 * security context, falling back to {@code SYSTEM} for scheduled jobs. Tracked in technical-debt.md.
 */
@Component
public class SystemActorProvider implements CurrentActorProvider {

    @Override
    public CurrentActor currentActor() {
        return CurrentActor.SYSTEM;
    }
}
