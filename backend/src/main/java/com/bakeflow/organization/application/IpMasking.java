package com.bakeflow.organization.application;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Masks a client IP for admin views (OQ-49): IPv4 to /24, IPv6 to /48. Unknown formats become {@code null}. */
final class IpMasking {

    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9A-Fa-f:.]+$");

    private IpMasking() {}

    static @Nullable String mask(@Nullable String ip) {
        if (ip == null || !IP_LITERAL.matcher(ip).matches()) {
            return null; // never resolve names
        }
        try {
            byte[] bytes = InetAddress.getByName(ip).getAddress();
            int keep = bytes.length == 4 ? 3 : 6;
            for (int i = keep; i < bytes.length; i++) {
                bytes[i] = 0;
            }
            return InetAddress.getByAddress(bytes).getHostAddress() + (bytes.length == 4 ? "/24" : "/48");
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
