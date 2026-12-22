package com.studyon.auth.security;

import com.studyon.auth.security.SessionService.SessionView;
import com.studyon.auth.security.TwoFactorService.RecoveryCodes;
import com.studyon.auth.security.TwoFactorService.Setup;
import com.studyon.auth.security.TwoFactorService.Status;
import com.studyon.global.security.AccessTokenProvider;
import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "계정 보안", description = "2단계 인증(OTP 앱), 로그인한 기기 목록·기기별 로그아웃")
@RestController
@RequestMapping("/api/me/security")
@RequiredArgsConstructor
public class AccountSecurityController {

    private final TwoFactorService twoFactorService;
    private final SessionService sessionService;

    public record CodeRequest(@NotBlank String code) {
    }

    @Operation(summary = "2단계 인증 상태")
    @GetMapping("/2fa")
    public Status twoFactor(@LoginMember Long memberId) {
        return twoFactorService.status(memberId);
    }

    @Operation(summary = "2단계 인증 켜기 ①: 비밀키·QR 내용 받기", description = "아직 켜지지 않는다. 인증 앱에 등록한 뒤 ②로 코드를 보내야 켜짐")
    @PostMapping("/2fa/setup")
    public Setup setup(@LoginMember Long memberId) {
        return twoFactorService.setup(memberId);
    }

    @Operation(summary = "2단계 인증 켜기 ②: 앱에 뜬 코드 확인", description = "맞으면 켜지고 복구 코드 10개를 이번 한 번만 돌려준다")
    @PostMapping("/2fa/enable")
    public RecoveryCodes enable(@LoginMember Long memberId, @Valid @RequestBody CodeRequest request) {
        return twoFactorService.enable(memberId, request.code());
    }

    @Operation(summary = "2단계 인증 끄기", description = "인증 앱 코드 또는 복구 코드 확인")
    @PostMapping("/2fa/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@LoginMember Long memberId, @Valid @RequestBody CodeRequest request) {
        twoFactorService.disable(memberId, request.code());
    }

    @Operation(summary = "복구 코드 새로 받기", description = "인증 앱 코드 확인. 예전 복구 코드는 모두 무효")
    @PostMapping("/2fa/recovery-codes")
    public RecoveryCodes recoveryCodes(@LoginMember Long memberId, @Valid @RequestBody CodeRequest request) {
        return twoFactorService.regenerateRecoveryCodes(memberId, request.code());
    }

    @Operation(summary = "로그인한 기기", description = "기기 이름(브라우저·OS), 대략의 IP, 로그인한 때, 마지막 사용. current 가 지금 이 기기")
    @GetMapping("/sessions")
    public List<SessionView> sessions(@LoginMember Long memberId, @AuthenticationPrincipal Jwt jwt) {
        return sessionService.list(memberId, sessionOf(jwt));
    }

    @Operation(summary = "이 기기 로그아웃시키기", description = "그 기기의 로그인 토큰을 지우고, 남은 Access Token 도 바로 막는다")
    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@LoginMember Long memberId, @PathVariable String sessionId) {
        sessionService.revoke(memberId, sessionId);
    }

    @Operation(summary = "지금 기기 말고 모두 로그아웃")
    @DeleteMapping("/sessions")
    public Map<String, Integer> revokeOthers(@LoginMember Long memberId, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("revoked", sessionService.revokeOthers(memberId, sessionOf(jwt)));
    }

    private static String sessionOf(Jwt jwt) {
        return jwt == null ? null : jwt.getClaimAsString(AccessTokenProvider.SESSION_CLAIM);
    }
}
