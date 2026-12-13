package com.studyon.push;

import com.studyon.global.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;

/**
 * VAPID 키: 환경변수(VAPID_PUBLIC_KEY/PRIVATE_KEY)가 있으면 그것을, 없으면 처음 한 번 만들어 DB 에 저장해 계속 쓴다.
 * → 운영자가 키를 따로 만들 필요 없이 바로 동작하고, 재시작·재배포해도 같은 키라 구독이 유지된다.
 */
@Slf4j
@Component
public class PushKeys {

    static final String PUBLIC = "vapid.public";
    static final String PRIVATE = "vapid.private";

    private final AppProperties properties;
    private final AppSettingRepository settings;
    private final TransactionTemplate tx;
    private volatile Keys keys;

    public record Keys(byte[] publicKey, ECPrivateKey privateKey, String publicKeyB64) {
    }

    public PushKeys(AppProperties properties, AppSettingRepository settings, PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.settings = settings;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Keys get() {
        Keys k = keys;
        if (k == null) {
            synchronized (this) {
                if (keys == null) {
                    keys = load();
                }
                k = keys;
            }
        }
        return k;
    }

    private Keys load() {
        AppProperties.Push push = properties.push();
        if (push != null && notBlank(push.vapidPublicKey()) && notBlank(push.vapidPrivateKey())) {
            return keys(push.vapidPublicKey(), push.vapidPrivateKey());
        }
        String[] stored = tx.execute(s -> read());
        if (stored == null) {
            KeyPair pair = WebPushCrypto.generateKeyPair();
            String pub = WebPushCrypto.b64(WebPushCrypto.rawPublic((ECPublicKey) pair.getPublic()));
            String priv = WebPushCrypto.b64(WebPushCrypto.rawPrivate((ECPrivateKey) pair.getPrivate()));
            try {
                tx.executeWithoutResult(s -> {
                    settings.save(new AppSetting(PUBLIC, pub));
                    settings.save(new AppSetting(PRIVATE, priv));
                });
                log.info("VAPID 키를 새로 만들어 저장했습니다 (공개키 {}…)", pub.substring(0, 12));
            } catch (DataIntegrityViolationException e) {
                // 다른 인스턴스가 먼저 만들었다 → 그걸 쓴다
            }
            stored = tx.execute(s -> read());
        }
        return keys(stored[0], stored[1]);
    }

    private String[] read() {
        return settings.findById(PUBLIC)
                .flatMap(pub -> settings.findById(PRIVATE).map(priv -> new String[]{pub.getValue(), priv.getValue()}))
                .orElse(null);
    }

    private static Keys keys(String publicB64, String privateB64) {
        try {
            byte[] pub = WebPushCrypto.unb64(publicB64);
            WebPushCrypto.publicKey(pub); // 형식 확인
            return new Keys(pub, WebPushCrypto.privateKey(WebPushCrypto.unb64(privateB64)), WebPushCrypto.b64(pub));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("VAPID 키 형식이 잘못됐습니다 (base64url P-256 공개키 65바이트 / 개인키 32바이트)", e);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
