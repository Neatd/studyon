package com.studyon.together;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.TogetherStarted;
import com.studyon.study.domain.Study;
import com.studyon.study.service.StudyAccess;
import com.studyon.together.TogetherHub.RoomChanged;
import com.studyon.together.TogetherTimer.Phase;
import com.studyon.together.TogetherTimer.Plan;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 함께 집중: 스터디원끼리 같은 뽀모도로를 돌리고, 지금 누가 방에 있는지 실시간으로 본다.
 * - 타이머: 시작 시각과 설정만 저장 (TogetherTimer 로 계산). 브라우저도 같은 계산을 하므로 매초 통신하지 않는다
 * - 방 안의 사람: SSE 연결 (TogetherHub). 들어오고/나가고/자리 비움/시작/멈춤 때만 새 상태를 보낸다
 * - 집중 시간 기록은 브라우저가 라운드가 끝날 때 기존 학습 기록 API 로 남긴다 (자리 비운 시간은 빼고)
 */
@Service
@RequiredArgsConstructor
public class TogetherService {

    /** 이 시간 안에 다시 시작하면 알림을 또 보내지 않는다 (시작·멈춤을 반복해 알림이 쏟아지지 않게) */
    static final Duration NOTIFY_COOLDOWN = Duration.ofMinutes(30);

    private final TogetherSessionRepository sessionRepository;
    private final StudyAccess studyAccess;
    private final MemberRepository memberRepository;
    private final TogetherHub hub;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    /** 서버 한 대 기준: 같은 스터디에서 동시에 두 번 시작되지 않게 */
    private final ConcurrentHashMap<Long, Object> startLocks = new ConcurrentHashMap<>();

    public record StartRequest(
            @NotNull @Min(5) @Max(90) Integer focusMinutes,
            @NotNull @Min(1) @Max(30) Integer breakMinutes,
            @NotNull @Min(1) @Max(8) Integer rounds) {
    }

    public record AwayRequest(boolean away) {
    }

    /** 시각은 모두 epoch 밀리초. 브라우저는 serverTime 과 자기 시계의 차이를 보정해서 남은 시간을 그린다 */
    public record SessionView(Long id, Long hostId, String hostNickname, int focusMinutes, int breakMinutes, int rounds,
                              long startedAt, long endsAt, String phase, int round, long phaseEndsAt) {
    }

    public record ParticipantView(Long memberId, String nickname, boolean away, long joinedAt) {
    }

    public record State(SessionView session, List<ParticipantView> participants, long serverTime) {
    }

    public State state(Long studyId, Long memberId) {
        studyAccess.requireMember(studyId, memberId);
        return snapshot(studyId);
    }

    public SseEmitter connect(Long studyId, Long memberId) {
        studyAccess.requireMember(studyId, memberId);
        String nickname = memberRepository.findById(memberId).map(Member::getNickname).orElse("스터디원");
        return hub.open(studyId, memberId, nickname); // 들어오면 RoomChanged → 모두에게(나 포함) 새 상태
    }

    public State start(Long studyId, Long memberId, StartRequest request) {
        studyAccess.requireMember(studyId, memberId);
        Study study = studyAccess.getStudy(studyId);
        Instant now = clock.instant();
        boolean shouldNotify;
        synchronized (startLocks.computeIfAbsent(studyId, id -> new Object())) {
            Optional<TogetherSession> last = sessionRepository.findFirstByStudyIdOrderByIdDesc(studyId);
            if (last.filter(s -> isActive(s, now)).isPresent()) {
                throw new BusinessException(ErrorCode.TOGETHER_ALREADY_RUNNING);
            }
            shouldNotify = last.map(s -> toInstant(s.getStartedAt()).isBefore(now.minus(NOTIFY_COOLDOWN))).orElse(true);
            sessionRepository.save(new TogetherSession(studyId, memberId, request.focusMinutes(), request.breakMinutes(),
                    request.rounds(), LocalDateTime.now(clock)));
        }
        if (shouldNotify) {
            Set<Long> here = hub.presence(studyId).stream().map(TogetherHub.Presence::memberId).collect(Collectors.toSet());
            String host = memberRepository.findById(memberId).map(Member::getNickname).orElse("스터디원");
            events.publishEvent(new TogetherStarted(studyId, study.getName(), memberId, host,
                    request.focusMinutes(), request.rounds(), here));
        }
        return broadcast(studyId);
    }

    /** 시작한 사람이나 스터디장만 */
    public State stop(Long studyId, Long memberId) {
        studyAccess.requireMember(studyId, memberId);
        TogetherSession session = sessionRepository.findFirstByStudyIdOrderByIdDesc(studyId)
                .filter(s -> isActive(s, clock.instant()))
                .orElseThrow(() -> new BusinessException(ErrorCode.TOGETHER_NOT_RUNNING));
        if (!session.getHostId().equals(memberId) && !studyAccess.getStudy(studyId).isLeader(memberId)) {
            throw new BusinessException(ErrorCode.NOT_TOGETHER_HOST);
        }
        session.end(LocalDateTime.now(clock));
        sessionRepository.save(session);
        return broadcast(studyId);
    }

    /** 방에 들어와 있을 때만 의미가 있다. 아니면 아무것도 바뀌지 않는다 */
    public void away(Long studyId, Long memberId, boolean away) {
        studyAccess.requireMember(studyId, memberId);
        hub.setAway(studyId, memberId, away);
    }

    @EventListener
    public void on(RoomChanged e) {
        broadcast(e.studyId());
    }

    private State broadcast(Long studyId) {
        State state = snapshot(studyId);
        hub.send(studyId, "state", state);
        return state;
    }

    State snapshot(Long studyId) {
        Instant now = clock.instant();
        SessionView session = sessionRepository.findFirstByStudyIdOrderByIdDesc(studyId)
                .filter(s -> isActive(s, now))
                .map(s -> view(s, now))
                .orElse(null);
        List<ParticipantView> participants = hub.presence(studyId).stream()
                .map(p -> new ParticipantView(p.memberId(), p.nickname(), p.away(), p.joinedAt().toEpochMilli()))
                .toList();
        return new State(session, participants, now.toEpochMilli());
    }

    private SessionView view(TogetherSession s, Instant now) {
        Plan plan = plan(s);
        Phase phase = TogetherTimer.at(plan, now);
        String host = memberRepository.findById(s.getHostId()).map(Member::getNickname).orElse("스터디원");
        return new SessionView(s.getId(), s.getHostId(), host, s.getFocusMinutes(), s.getBreakMinutes(), s.getRounds(),
                plan.startedAt().toEpochMilli(), plan.endsAt().toEpochMilli(), phase.kind().name(), phase.round(),
                phase.endsAt().toEpochMilli());
    }

    private boolean isActive(TogetherSession s, Instant now) {
        return s.getEndedAt() == null && now.isBefore(plan(s).endsAt());
    }

    private Plan plan(TogetherSession s) {
        return new Plan(toInstant(s.getStartedAt()), s.getFocusMinutes(), s.getBreakMinutes(), s.getRounds());
    }

    private Instant toInstant(LocalDateTime time) {
        return time.atZone(clock.getZone()).toInstant();
    }
}
