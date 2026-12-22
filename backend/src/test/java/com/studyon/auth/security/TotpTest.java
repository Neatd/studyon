package com.studyon.auth.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TotpTest {

    /** RFC 6238 부록 B (SHA-1, 8자리) */
    @Test
    void RFC_6238_테스트_벡터와_같다() {
        byte[] key = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        long[][] vectors = {
                {59L, 94287082L}, {1111111109L, 7081804L}, {1111111111L, 14050471L},
                {1234567890L, 89005924L}, {2000000000L, 69279037L}, {20000000000L, 65353130L},
        };
        for (long[] v : vectors) {
            assertThat(Totp.code(key, Totp.step(Instant.ofEpochSecond(v[0])), 8)).isEqualTo("%08d".formatted(v[1]));
        }
    }

    @Test
    void 앞뒤_30초까지_받고_이미_쓴_칸과_그_이전은_거절한다() {
        String secret = Totp.newSecret();
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        long step = Totp.step(now);

        assertThat(Totp.verify(secret, Totp.code(secret, step - 1), now, null)).hasValue(step - 1);
        assertThat(Totp.verify(secret, Totp.code(secret, step + 1), now, null)).hasValue(step + 1);
        assertThat(Totp.verify(secret, Totp.code(secret, step - 2), now, null)).isEmpty();
        // 공백이 섞여도 된다
        String code = Totp.code(secret, step);
        assertThat(Totp.verify(secret, code.substring(0, 3) + " " + code.substring(3), now, null)).hasValue(step);
        // 재사용 방지
        assertThat(Totp.verify(secret, code, now, step)).isEmpty();
        assertThat(Totp.verify(secret, Totp.code(secret, step - 1), now, step)).isEmpty();
        assertThat(Totp.verify(secret, Totp.code(secret, step + 1), now, step)).hasValue(step + 1);
        assertThat(Totp.verify(secret, "abcdef", now, null)).isEmpty();
    }

    @Test
    void Base32_왕복과_인증_앱_주소() {
        byte[] data = {0, 1, 2, (byte) 0xfe, (byte) 0xff, 42, 7};
        assertThat(Totp.Base32.decode(Totp.Base32.encode(data))).isEqualTo(data);
        assertThat(Totp.Base32.encode("foobar".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YTBOI");
        assertThat(Totp.newSecret()).hasSize(32).matches("[A-Z2-7]+");
        assertThat(Totp.uri("StudyOn", "a b@x.dev", "ABC"))
                .startsWith("otpauth://totp/StudyOn:a%20b%40x.dev?secret=ABC")
                .contains("issuer=StudyOn");
    }

    @Test
    void 비밀값은_서버_키로_암호화해_저장하고_다른_키로는_못_연다() {
        SecretBox box = new SecretBox("server-secret-1");
        String sealed = box.seal("JBSWY3DPEHPK3PXP");
        assertThat(sealed).startsWith("v1:").doesNotContain("JBSWY3DPEHPK3PXP");
        assertThat(box.seal("JBSWY3DPEHPK3PXP")).isNotEqualTo(sealed);
        assertThat(box.open(sealed)).isEqualTo("JBSWY3DPEHPK3PXP");
        assertThatThrownBy(() -> new SecretBox("other-secret").open(sealed)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void 기기_이름과_IP_가리기() {
        assertThat(DeviceLabel.of("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"))
                .isEqualTo("Chrome · macOS");
        assertThat(DeviceLabel.of("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"))
                .isEqualTo("Safari · iPhone");
        assertThat(DeviceLabel.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"))
                .isEqualTo("Edge · Windows");
        assertThat(DeviceLabel.of(null)).isEqualTo(DeviceLabel.UNKNOWN);
        assertThat(DeviceLabel.maskIp("203.0.113.42")).isEqualTo("203.0.*.*");
        assertThat(DeviceLabel.maskIp("2001:db8:85a3::8a2e")).isEqualTo("2001:db8:…");
    }
}
