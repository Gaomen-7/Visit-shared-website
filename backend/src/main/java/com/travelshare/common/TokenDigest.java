package com.travelshare.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Token 唯一标识：JWT 字符串的 SHA-256 摘要（十六进制小写）。
 *
 * <p>不改 JWT payload、不加新 claim——存量 token 与 P1 之后签发的 token 用同一套标识算法。
 */
public final class TokenDigest {

    public static String sha256Hex(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK 不提供 SHA-256", e);
        }
    }

    private TokenDigest() {
    }
}
