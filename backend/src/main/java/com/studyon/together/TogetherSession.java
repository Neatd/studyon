package com.studyon.together;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 스터디의 함께 집중 한 번. 끝나는 시각은 설정으로 계산하고, 중간에 멈추면 endedAt 을 남긴다 */
@Getter
@Entity
@Table(name = "study_together_sessions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TogetherSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "study_id", nullable = false)
    private Long studyId;

    @Column(name = "host_id", nullable = false)
    private Long hostId;

    @Column(name = "focus_minutes", nullable = false)
    private int focusMinutes;

    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes;

    @Column(nullable = false)
    private int rounds;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    public TogetherSession(Long studyId, Long hostId, int focusMinutes, int breakMinutes, int rounds, LocalDateTime startedAt) {
        this.studyId = studyId;
        this.hostId = hostId;
        this.focusMinutes = focusMinutes;
        this.breakMinutes = breakMinutes;
        this.rounds = rounds;
        this.startedAt = startedAt;
    }

    public void end(LocalDateTime now) {
        this.endedAt = now;
    }
}
