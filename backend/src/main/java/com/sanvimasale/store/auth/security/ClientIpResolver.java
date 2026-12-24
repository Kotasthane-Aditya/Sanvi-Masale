package com.sanvimasale.store.auth.security;

import com.sanvimasale.store.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class ClientIpResolver {

    private final AuthProperties properties;

    public ClientIpResolver(AuthProperties properties) {
        this.properties = properties;
    }

    /**
     * Trust X-Forwarded-For / X-Real-IP only when the direct peer is an explicitly
     * configured reverse proxy. Uses the rightmost non-trusted address in the chain
     * to avoid client-supplied prefix spoofing.
     */
    public String resolve(HttpServletRequest request) {
        if (request == null) return "unknown";
        String remote = trim(request.getRemoteAddr());
        if (properties.trustForwardedHeaders() && isTrustedProxy(remote)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                List<String> chain = Arrays.stream(forwarded.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
                for (int i = chain.size() - 1; i >= 0; i--) {
                    String candidate = trim(chain.get(i));
                    if (!isTrustedProxy(candidate)) {
                        return candidate;
                    }
                }
            }
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return trim(realIp.trim());
            }
        }
        return remote;
    }

    private boolean isTrustedProxy(String ip) {
        if (ip == null || ip.isBlank()) return false;
        List<String> trusted = properties.trustedProxyIps();
        if (trusted == null) return false;
        for (String entry : trusted) {
            if (entry == null || entry.isBlank()) continue;
            String normalized = entry.trim().toLowerCase(Locale.ROOT);
            if (normalized.equals(ip.toLowerCase(Locale.ROOT))
                    || (normalized.contains("/") && cidrMatches(ip, normalized))) {
                return true;
            }
        }
        return false;
    }

    private boolean cidrMatches(String ip, String cidr) {
        try {
            String[] parts = cidr.split("/");
            int prefix = Integer.parseInt(parts[1]);
            byte[] addr = toBytes(ip);
            byte[] net = toBytes(parts[0]);
            if (addr == null || net == null || addr.length != net.length) return false;
            int fullBytes = prefix / 8;
            int bits = prefix % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (addr[i] != net[i]) return false;
            }
            if (bits > 0) {
                int mask = 0xFF << (8 - bits);
                return (addr[fullBytes] & mask) == (net[fullBytes] & mask);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private byte[] toBytes(String ip) {
        if (ip.contains(":")) return null; // IPv6 CIDR matching not supported; use exact entries
        String[] octets = ip.split("\\.");
        if (octets.length != 4) return null;
        byte[] bytes = new byte[4];
        try {
            for (int i = 0; i < 4; i++) {
                int value = Integer.parseInt(octets[i]);
                if (value < 0 || value > 255) return null;
                bytes[i] = (byte) value;
            }
            return bytes;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String trim(String value) {
        if (value == null) return "unknown";
        return value.length() > 64 ? value.substring(0, 64) : value;
    }
}
