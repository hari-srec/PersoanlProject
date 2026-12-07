package com.bakeflow.auth.infrastructure.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/**
 * Loads {@code auth/eff-large-wordlist.txt} (EFF Large Wordlist, CC BY 3.0 US; see
 * {@code eff-large-wordlist.NOTICE.txt}). Lines are {@code <dice number><TAB><word>}. Only words of 3–9 lower-case
 * letters are used: the four hyphenated entries would make hyphen-joined passwords ambiguous (ADR-051).
 */
public final class EffWordList {

    public static final String RESOURCE = "auth/eff-large-wordlist.txt";

    /** Entries in the published list. */
    public static final int PUBLISHED_ENTRIES = 7_776;

    /** Entries used after skipping the hyphenated ones. */
    public static final int USABLE_WORDS = 7_772;

    private static final Pattern WORD = Pattern.compile("^[a-z]{3,9}$");

    private EffWordList() {}

    /** All entries of the file (words only, in file order). */
    public static List<String> allEntries() {
        List<String> entries = new ArrayList<>();
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.strip().split("\\s+");
                if (parts.length == 2) {
                    entries.add(parts[1]);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
        return List.copyOf(entries);
    }

    /** The words used for temporary passwords: unique, 3–9 lower-case letters. */
    public static List<String> load() {
        List<String> words = List.copyOf(new LinkedHashSet<>(
                allEntries().stream().filter(w -> WORD.matcher(w).matches()).toList()));
        if (words.size() != USABLE_WORDS) {
            throw new IllegalStateException(
                    RESOURCE + " has " + words.size() + " usable words, expected " + USABLE_WORDS);
        }
        return words;
    }
}
