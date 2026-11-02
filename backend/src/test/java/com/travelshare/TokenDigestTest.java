package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.travelshare.common.TokenDigest;

/**
 * Token 标识的纯函数断言（不依赖 Redis / Spring）。
 * 期望值取自独立事实源：SHA-256("hello") 的公开标准摘要。
 */
class TokenDigestTest {

    @Test
    void sha256HexMatchesKnownDigestInLowercase() {
        assertThat(TokenDigest.sha256Hex("hello"))
                .isEqualTo("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
    }

    @Test
    void sha256HexIsStableAndSixtyFourHexChars() {
        String first = TokenDigest.sha256Hex("token-a");
        assertThat(TokenDigest.sha256Hex("token-a")).isEqualTo(first);
        assertThat(TokenDigest.sha256Hex("token-b")).isNotEqualTo(first);
        assertThat(first).matches("[0-9a-f]{64}");
    }
}
