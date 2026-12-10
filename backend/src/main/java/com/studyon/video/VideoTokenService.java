package com.studyon.video;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.service.StudyAccess;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * 화상 스터디방 입장 토큰 발급 (LiveKit)
 *
 * OpenVidu 3 도 내부적으로 LiveKit 을 사용하므로, LiveKit 규격의 Access Token(JWT)을 직접 발급한다.
 * - 스터디 멤버만 해당 스터디 방(study-{id})에 입장할 수 있다.
 * - 토큰 발급은 반드시 서버에서: API Secret 이 브라우저에 노출되면 누구나 방을 만들 수 있다.
 *
 * (기존 코드는 프론트가 localhost:5000 의 별도 서버를 호출했는데, 그 서버 코드가 어느 저장소에도 없었음)
 */
@Service
public class VideoTokenService {

    private final AppProperties properties;
    private final StudyAccess studyAccess;
    private final Clock clock;
    private final JwtEncoder liveKitEncoder;

    public VideoTokenService(AppProperties properties, StudyAccess studyAccess, Clock clock) {
        this.properties = properties;
        this.studyAccess = studyAccess;
        this.clock = clock;
        byte[] secret = properties.livekit().apiSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("LIVEKIT_API_SECRET 은 32바이트 이상이어야 합니다.");
        }
        this.liveKitEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(secret, "HmacSHA256")));
    }

    public record VideoTokenResponse(String serverUrl, String roomName, String token) {
    }

    @Transactional(readOnly = true)
    public VideoTokenResponse issue(Long studyId, Long memberId) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        Member member = membership.getMember();
        if (member == null) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        String roomName = "study-" + studyId;
        Instant now = clock.instant();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.livekit().apiKey())
                .subject(String.valueOf(member.getId()))   // LiveKit identity
                .notBefore(now)
                .expiresAt(now.plus(properties.livekit().tokenTtl()))
                .claim("name", member.getNickname())       // 화면에 보일 이름
                .claim("video", Map.of(
                        "room", roomName,
                        "roomJoin", true,
                        "canPublish", true,
                        "canSubscribe", true,
                        "canPublishData", true,          // 채팅
                        "canUpdateOwnMetadata", true))   // 내 집중/자세 상태를 attributes 로 공유
                .build();

        String token = liveKitEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new VideoTokenResponse(properties.livekit().url(), roomName, token);
    }
}
