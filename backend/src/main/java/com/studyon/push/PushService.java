package com.studyon.push;

import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 웹 푸시 보내기.
 * - 알림을 저장한 트랜잭션이 커밋된 뒤에, 별도 (가상) 스레드에서 보낸다 → 푸시 서비스가 느려도 요청이 기다리지 않는다
 * - 푸시 서비스가 404/410 을 주면 그 구독은 만료된 것이라 지운다
 */
@Slf4j
@Service
public class PushService {

    static final int MAX_SUBSCRIPTIONS_PER_MEMBER = 10;
    static final int TTL_SECONDS = 24 * 3600;

    private final PushSubscriptionRepository repository;
    private final PushKeys keys;
    private final AppProperties properties;
    private final Clock clock;
    private final RestClient restClient;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public PushService(PushSubscriptionRepository repository, PushKeys keys, AppProperties properties, Clock clock) {
        this.repository = repository;
        this.keys = keys;
        this.properties = properties;
        this.clock = clock;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public record Subscribe(String endpoint, String p256dh, String auth) {
    }

    public String publicKey() {
        return keys.get().publicKeyB64();
    }

    @Transactional
    public void subscribe(Long memberId, Subscribe request) {
        if (!PushEndpoints.allowed(request.endpoint())) {
            throw new BusinessException(ErrorCode.INVALID_PUSH_SUBSCRIPTION);
        }
        try {
            WebPushCrypto.publicKey(WebPushCrypto.unb64(request.p256dh()));
            if (WebPushCrypto.unb64(request.auth()).length < 16) {
                throw new IllegalArgumentException();
            }
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_PUSH_SUBSCRIPTION);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        repository.findByEndpoint(request.endpoint()).ifPresentOrElse(
                s -> s.update(memberId, request.p256dh(), request.auth(), now),
                () -> repository.save(new PushSubscription(memberId, request.endpoint(), request.p256dh(), request.auth(), now)));
        // 기기가 너무 많으면 오래된 것부터 정리
        List<PushSubscription> mine = repository.findByMemberIdOrderByCreatedAtAsc(memberId);
        if (mine.size() > MAX_SUBSCRIPTIONS_PER_MEMBER) {
            repository.deleteAll(mine.subList(0, mine.size() - MAX_SUBSCRIPTIONS_PER_MEMBER));
        }
    }

    /** 이 브라우저 구독 해제 (내 구독일 때만) */
    @Transactional
    public void unsubscribe(Long memberId, String endpoint) {
        repository.findByEndpoint(endpoint).filter(s -> s.getMemberId().equals(memberId)).ifPresent(repository::delete);
    }

    /** 알림 저장이 커밋된 뒤 보낸다 (트랜잭션 밖이면 바로) */
    public void sendAfterCommit(Map<Long, PushMessage> messageByMember) {
        if (messageByMember.isEmpty()) {
            return;
        }
        Runnable dispatch = () -> executor.execute(() -> sendNow(messageByMember));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
        } else {
            dispatch.run();
        }
    }

    /** 바로 보내고 성공한 기기 수를 돌려준다 (테스트 알림·저녁 알림용) */
    public int sendNow(Map<Long, PushMessage> messageByMember) {
        List<PushSubscription> subscriptions = repository.findByMemberIdIn(messageByMember.keySet());
        int delivered = 0;
        for (PushSubscription s : subscriptions) {
            if (send(s, messageByMember.get(s.getMemberId()))) {
                delivered++;
            }
        }
        return delivered;
    }

    public List<Long> subscribedMemberIds() {
        return repository.findSubscribedMemberIds();
    }

    public int deviceCount(Long memberId) {
        return repository.findByMemberIdOrderByCreatedAtAsc(memberId).size();
    }

    private boolean send(PushSubscription s, PushMessage message) {
        if (message == null || !PushEndpoints.allowed(s.getEndpoint())) {
            return false;
        }
        try {
            PushKeys.Keys k = keys.get();
            byte[] body = WebPushCrypto.encrypt(message.toJson().getBytes(StandardCharsets.UTF_8),
                    WebPushCrypto.unb64(s.getP256dh()), WebPushCrypto.unb64(s.getAuth()));
            HttpStatusCode status = restClient.post()
                    .uri(s.getEndpoint())
                    .header("Authorization", Vapid.authorization(s.getEndpoint(), subject(), k.publicKey(), k.privateKey(), clock.instant()))
                    .header("TTL", String.valueOf(TTL_SECONDS))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Urgency", "normal")
                    .header("Content-Type", "application/octet-stream")
                    .body(body)
                    .exchange((request, response) -> response.getStatusCode(), true);
            if (status.value() == 404 || status.value() == 410) {
                repository.delete(s); // 브라우저가 구독을 버렸다
                log.info("push_expired member={}", s.getMemberId());
                return false;
            }
            if (status.isError()) {
                log.warn("push_failed member={} status={}", s.getMemberId(), status.value());
                return false;
            }
            return true;
        } catch (RestClientException | IllegalStateException | IllegalArgumentException e) {
            log.warn("push_failed member={} reason={}", s.getMemberId(), e.getMessage());
            return false;
        }
    }

    private String subject() {
        AppProperties.Push push = properties.push();
        return push == null || push.subject() == null || push.subject().isBlank() ? "mailto:admin@studyon.app" : push.subject();
    }

}
