package com.techdesk.asset;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;

import com.techdesk.common.BusinessRuleException;

/**
 * Validates and normalises MAC and IP addresses, so the same address is always stored in
 * the same form (and duplicates can be detected).
 */
public final class NetworkAddresses {

    /** Six hex pairs separated consistently by ':' or '-', or not separated at all. */
    private static final Pattern MAC_PATTERN =
            Pattern.compile("^[0-9A-F]{2}([:-]?)[0-9A-F]{2}(\\1[0-9A-F]{2}){4}$", Pattern.CASE_INSENSITIVE);

    private static final String IPV4_OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern IPV4_PATTERN =
            Pattern.compile("^" + IPV4_OCTET + "(\\." + IPV4_OCTET + "){3}$");

    /** Characters that may appear in an IPv6 literal (embedded IPv4 included). */
    private static final Pattern IPV6_CHARACTERS = Pattern.compile("^[0-9A-Fa-f:.]+$");

    private NetworkAddresses() {
    }

    /** Converts e.g. {@code 02-1a-2b-3c-4d-5e} to {@code 02:1A:2B:3C:4D:5E}. */
    public static String normalizeMac(String macAddress) {
        String trimmed = macAddress.trim();
        if (!MAC_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessRuleException("Invalid MAC address: " + macAddress);
        }
        String hex = trimmed.replaceAll("[:-]", "").toUpperCase(Locale.ROOT);
        StringBuilder normalized = new StringBuilder();
        for (int i = 0; i < hex.length(); i += 2) {
            if (i > 0) {
                normalized.append(':');
            }
            normalized.append(hex, i, i + 2);
        }
        return normalized.toString();
    }

    /** Accepts IPv4 (dotted decimal) and IPv6. IPv6 is returned in Java's canonical form. */
    public static String normalizeIp(String ipAddress) {
        String trimmed = ipAddress.trim();
        if (IPV4_PATTERN.matcher(trimmed).matches()) {
            return trimmed;
        }
        // The character check guarantees InetAddress parses a literal and never does a DNS lookup.
        if (trimmed.contains(":") && IPV6_CHARACTERS.matcher(trimmed).matches()) {
            try {
                InetAddress address = InetAddress.getByName(trimmed);
                if (address instanceof Inet6Address) {
                    return address.getHostAddress();
                }
            } catch (UnknownHostException exception) {
                // Not a valid IPv6 literal; reported below.
            }
        }
        throw new BusinessRuleException("Invalid IP address: " + ipAddress);
    }
}
