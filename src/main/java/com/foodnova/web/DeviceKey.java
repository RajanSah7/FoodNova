package com.foodnova.web;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Coarse device fingerprint for rate limiting: client IP + user agent, hashed. */
public final class DeviceKey {
    private DeviceKey() {}

    public static String of(HttpServletRequest req) {
        String ip = req.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) ip = req.getRemoteAddr();
        else ip = ip.split(",")[0].trim();
        String ua = req.getHeader("User-Agent");
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest((ip + "|" + ua).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 16);
        } catch (Exception e) {
            return ip;
        }
    }
}
