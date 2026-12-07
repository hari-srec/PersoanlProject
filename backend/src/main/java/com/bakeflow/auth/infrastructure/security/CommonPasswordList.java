package com.bakeflow.auth.infrastructure.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;

/**
 * Loads {@code auth/common-passwords.txt} (SecLists top 10,000, MIT licence; see
 * {@code common-passwords.NOTICE.txt}) as a lower-case set.
 */
public final class CommonPasswordList {

    public static final String RESOURCE = "auth/common-passwords.txt";

    private CommonPasswordList() {}

    public static Set<String> load() {
        Set<String> passwords = new HashSet<>();
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String entry = line.strip();
                if (!entry.isEmpty()) {
                    passwords.add(entry.toLowerCase(Locale.ROOT));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
        if (passwords.isEmpty()) {
            throw new IllegalStateException(RESOURCE + " is empty");
        }
        return Set.copyOf(passwords);
    }
}
