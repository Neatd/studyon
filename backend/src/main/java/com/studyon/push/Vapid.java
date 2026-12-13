package com.studyon.push;


import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Instant;

/**
 * VAPID (RFC 8292): 이 서버가 보낸 푸시라는 걸 푸시 서비스에 증명하는 서명.
 * ES256 JWT 를 JDK 의 P1363 형식 서명(r||s)으로 만든다.
 */
public final class Vapid {

    private Vapid() {
    }

    /** Authorization 헤더 값: "vapid t=JWT, k=공개키" */
    public static String authorization(String endpoint, String subject, byte[] publicKey, ECPrivateKey privateKey, Instant now) {
        URI uri = URI.create(endpoint);
        String audience = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        long exp = now.plusSeconds(12 * 3600).getEpochSecond(); // 최대 24시간
        String header = WebPushCrypto.b64("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String claims = WebPushCrypto.b64(("{\"aud\":\"" + audience + "\",\"exp\":" + exp + ",\"sub\":\"" + subject + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        String signingInput = header + "." + claims;
        try {
            Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(privateKey);
            signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            String jwt = signingInput + "." + WebPushCrypto.b64(signer.sign());
            return "vapid t=" + jwt + ", k=" + WebPushCrypto.b64(publicKey);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("VAPID 서명 실패", e);
        }
    }
}
