package com.studyon.report.service;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.post.domain.Post;
import com.studyon.post.domain.PostRepository;
import com.studyon.report.domain.Report;
import com.studyon.report.domain.ReportReason;
import com.studyon.report.domain.ReportRepository;
import com.studyon.report.domain.ReportStatus;
import com.studyon.report.domain.ReportTargetType;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyRepository;
import com.studyon.study.service.StudyAccess;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 신고 접수.
 * 서로 다른 3명이 신고하면 운영자가 보기 전이라도 자동으로 숨긴다 (1인 운영이라 바로 대응하지 못할 때의 안전장치).
 * 운영자가 '문제없음'으로 처리하면 다시 보이게 된다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ReportService {

    public static final int AUTO_HIDE_THRESHOLD = 3;

    private final ReportRepository reportRepository;
    private final PostRepository postRepository;
    private final StudyRepository studyRepository;
    private final StudyAccess studyAccess;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public void report(Long reporterId, ReportTargetType type, Long targetId, ReportReason reason, String detail) {
        switch (type) {
            case POST -> {
                Post post = postRepository.findById(targetId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
                studyAccess.requireMember(post.getStudy().getId(), reporterId); // 볼 수 있는 글만 신고
                if (post.isAuthor(reporterId)) {
                    throw new BusinessException(ErrorCode.CANNOT_REPORT_OWN);
                }
            }
            case STUDY -> {
                Study study = studyRepository.findById(targetId)
                        .orElseThrow(() -> new BusinessException(ErrorCode.STUDY_NOT_FOUND));
                if (study.isLeader(reporterId)) {
                    throw new BusinessException(ErrorCode.CANNOT_REPORT_OWN);
                }
            }
        }
        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetId(reporterId, type, targetId)) {
            throw new BusinessException(ErrorCode.ALREADY_REPORTED);
        }
        String trimmed = detail == null || detail.isBlank() ? null : detail.trim();
        reportRepository.save(new Report(reporterId, type, targetId, reason, trimmed, LocalDateTime.now(clock)));
        meterRegistry.counter("studyon.reports", "type", type.name(), "reason", reason.name()).increment();

        if (reportRepository.countByTargetTypeAndTargetIdAndStatus(type, targetId, ReportStatus.OPEN) >= AUTO_HIDE_THRESHOLD) {
            setHidden(type, targetId, true);
            log.warn("신고 {}건 누적으로 자동 숨김: {} #{}", AUTO_HIDE_THRESHOLD, type, targetId);
        }
    }

    /** 대상 숨김/해제. 이미 삭제된 대상이면 아무것도 하지 않는다 */
    public void setHidden(ReportTargetType type, Long targetId, boolean hidden) {
        switch (type) {
            case POST -> postRepository.findById(targetId).ifPresent(p -> p.changeHidden(hidden));
            case STUDY -> studyRepository.findById(targetId).ifPresent(s -> s.changeHidden(hidden));
        }
    }
}
