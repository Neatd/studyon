package com.studyon.push;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class WebPushCryptoTest {

    @Test
    void RFC_8291_부록_A_예제와_한_바이트도_다르지_않게_암호화한다() throws Exception {
        byte[] asPrivate = WebPushCrypto.unb64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        byte[] asPublic = WebPushCrypto.unb64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] uaPublic = WebPushCrypto.unb64("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] salt = WebPushCrypto.unb64("DGv6ra1nlYgDCS1FRnbzlw");
        byte[] auth = WebPushCrypto.unb64("BTBZMqHH6r4Tts7J_aSIgg");
        KeyPair serverKeys = new KeyPair(WebPushCrypto.publicKey(asPublic), WebPushCrypto.privateKey(asPrivate));

        byte[] body = WebPushCrypto.encrypt("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                uaPublic, auth, salt, serverKeys);

        assertThat(WebPushCrypto.b64(body)).isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void 매번_새_salt_와_임시_키를_쓴다() {
        KeyPair ua = WebPushCrypto.generateKeyPair();
        byte[] uaPublic = WebPushCrypto.rawPublic((ECPublicKey) ua.getPublic());
        byte[] auth = new byte[16];
        byte[] a = WebPushCrypto.encrypt("같은 내용".getBytes(StandardCharsets.UTF_8), uaPublic, auth);
        byte[] b = WebPushCrypto.encrypt("같은 내용".getBytes(StandardCharsets.UTF_8), uaPublic, auth);
        assertThat(a).isNotEqualTo(b);
        assertThat(a.length).isEqualTo(16 + 4 + 1 + 65 + "같은 내용".getBytes(StandardCharsets.UTF_8).length + 1 + 16);
    }

    @Test
    void VAPID_서명은_공개키로_검증되고_대상은_푸시_서비스_출처다() throws Exception {
        KeyPair keys = WebPushCrypto.generateKeyPair();
        byte[] publicKey = WebPushCrypto.rawPublic((ECPublicKey) keys.getPublic());
        String header = Vapid.authorization("https://fcm.googleapis.com/fcm/send/abc", "mailto:admin@studyon.app",
                publicKey, (ECPrivateKey) keys.getPrivate(), Instant.parse("2026-12-14T00:00:00Z"));

        assertThat(header).startsWith("vapid t=").endsWith(", k=" + WebPushCrypto.b64(publicKey));
        String[] jwt = header.substring("vapid t=".length(), header.indexOf(", k=")).split("\\.");
        String claims = new String(WebPushCrypto.unb64(jwt[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"aud\":\"https://fcm.googleapis.com\"").contains("\"sub\":\"mailto:admin@studyon.app\"");

        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(keys.getPublic());
        verifier.update((jwt[0] + "." + jwt[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(WebPushCrypto.unb64(jwt[2]))).isTrue();
    }
}
