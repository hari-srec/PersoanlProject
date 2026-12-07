package com.bakeflow.shared.db;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds case-insensitive string comparisons in a MySQL CHECK clause (as stored in
 * {@code information_schema.CHECK_CONSTRAINTS}). Our tables use {@code utf8mb4_0900_ai_ci}, so {@code IN ('A')},
 * {@code = 'A'}, {@code LIKE 'A%'}, {@code REGEXP} / {@code RLIKE} and {@code REGEXP_LIKE} without match type
 * {@code 'c'} all accept lower-case input (TD-20). The one approved form is {@code REGEXP_LIKE(col, '^…$', 'c')}
 * (coding-conventions §4.3).
 *
 * <p>Deliberately simple and strict: it flags any of these constructs next to a string literal, even where a
 * collation override would make it safe, because one uniform pattern is easier to review than exceptions.
 */
final class CheckConstraintCaseRule {

    private static final String LITERAL = "\\s*(?:_[a-z0-9]+\\s*)?'";
    private static final Pattern IN_LIST = Pattern.compile("\\bin\\s*\\(" + LITERAL);
    private static final Pattern EQUALS_LITERAL = Pattern.compile("(?:=|<>|!=)" + LITERAL);
    private static final Pattern LITERAL_EQUALS = Pattern.compile("'\\s*(?:=|<>|!=)");
    private static final Pattern LIKE = Pattern.compile("\\blike\\b" + LITERAL);
    private static final Pattern REGEXP_OPERATOR = Pattern.compile("\\b(?:regexp|rlike)\\b");
    private static final Pattern REGEXP_LIKE = Pattern.compile("\\bregexp_like\\s*\\(");

    private CheckConstraintCaseRule() {}

    /** Problems found in one clause; empty when every string comparison is case-sensitive. */
    static List<String> problems(String checkClause) {
        String clause = checkClause.replace("\\'", "'").toLowerCase(Locale.ROOT);
        String outsideLiterals = blankOutLiterals(clause);
        List<String> problems = new ArrayList<>();
        if (IN_LIST.matcher(outsideLiterals).find()) {
            problems.add("IN (...) with string literals is case-insensitive");
        }
        if (EQUALS_LITERAL.matcher(outsideLiterals).find()
                || LITERAL_EQUALS.matcher(outsideLiterals).find()) {
            problems.add("= / <> against a string literal is case-insensitive");
        }
        if (LIKE.matcher(outsideLiterals).find()) {
            problems.add("LIKE is case-insensitive");
        }
        if (REGEXP_OPERATOR.matcher(outsideLiterals).find()) {
            problems.add("REGEXP / RLIKE operator is case-insensitive");
        }
        Matcher call = REGEXP_LIKE.matcher(outsideLiterals);
        while (call.find()) {
            List<String> args = arguments(clause, call.end());
            if (args.size() < 3 || !isCaseSensitiveMatchType(args.get(2))) {
                problems.add("REGEXP_LIKE without match type 'c' is case-insensitive");
            }
        }
        return problems;
    }

    /** MySQL: when both 'c' and 'i' are given, the rightmost one wins. */
    private static boolean isCaseSensitiveMatchType(String argument) {
        int start = argument.indexOf('\'');
        int end = argument.lastIndexOf('\'');
        if (start < 0 || end <= start) {
            return false;
        }
        String flags = argument.substring(start + 1, end);
        return flags.lastIndexOf('c') > flags.lastIndexOf('i');
    }

    /** Top-level arguments of a call whose opening parenthesis ends just before {@code from}. */
    private static List<String> arguments(String clause, int from) {
        List<String> args = new ArrayList<>();
        int depth = 0;
        boolean inLiteral = false;
        StringBuilder current = new StringBuilder();
        for (int i = from; i < clause.length(); i++) {
            char c = clause.charAt(i);
            if (c == '\'') {
                inLiteral = !inLiteral;
            } else if (!inLiteral && c == '(') {
                depth++;
            } else if (!inLiteral && c == ')') {
                if (depth == 0) {
                    args.add(current.toString().trim());
                    return args;
                }
                depth--;
            } else if (!inLiteral && depth == 0 && c == ',') {
                args.add(current.toString().trim());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        args.add(current.toString().trim());
        return args;
    }

    /** Replaces the content of string literals with spaces so keywords inside patterns are not matched. */
    private static String blankOutLiterals(String clause) {
        StringBuilder out = new StringBuilder(clause.length());
        boolean inLiteral = false;
        for (char c : clause.toCharArray()) {
            if (c == '\'') {
                inLiteral = !inLiteral;
                out.append(c);
            } else {
                out.append(inLiteral ? ' ' : c);
            }
        }
        return out.toString();
    }
}
