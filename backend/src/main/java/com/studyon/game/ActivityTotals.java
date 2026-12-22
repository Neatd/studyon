package com.studyon.game;

import com.studyon.flashcard.domain.FlashcardReviewRepository;
import com.studyon.game.Xp.Activity;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.studylog.domain.RankingTotal;
import com.studyon.studylog.domain.StudyLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 기간 동안 회원별 활동(집중·문제집·복습)을 모은다. 세 번의 GROUP BY 를 합치는 것뿐이라
 * XP 를 따로 쌓는 장부가 없고, 기록을 지우면(탈퇴 등) XP 도 자연히 사라진다.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityTotals {

    private final StudyLogRepository studyLogRepository;
    private final QuizAttemptRepository attemptRepository;
    private final FlashcardReviewRepository reviewRepository;

    /** 모든 회원 (주간 리그): 합계와 정렬까지 끝낸 순위표를 60초 캐시 (요청마다 수만 명을 정렬하지 않게) */
    @Cacheable(cacheNames = "league", key = "#from.toString() + '~' + #to.toString()")
    public Standings standings(LocalDateTime from, LocalDateTime to) {
        return Standings.of(merge(studyLogRepository.sumFocusByMember(from, to), attemptRepository.countByMember(from, to),
                reviewRepository.countByMember(from, to), null));
    }

    /** 일부 회원만 (스터디 리그·챌린지·내 프로필) */
    public Map<Long, Activity> of(Collection<Long> memberIds, LocalDateTime from, LocalDateTime to) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return merge(studyLogRepository.sumFocusByMember(from, to, memberIds), attemptRepository.countByMember(from, to, memberIds),
                reviewRepository.countByMember(from, to, memberIds), memberIds);
    }

    private static Map<Long, Activity> merge(List<RankingTotal> focus, List<MemberCount> quizzes, List<MemberCount> reviews,
                                             Collection<Long> only) {
        Map<Long, Activity> out = new HashMap<>();
        for (RankingTotal f : focus) {
            out.merge(f.id(), new Activity(f.totalSeconds() == null ? 0 : f.totalSeconds(), 0, 0, 0), Activity::plus);
        }
        for (MemberCount q : quizzes) {
            if (only == null || only.contains(q.getMemberId())) {
                out.merge(q.getMemberId(), new Activity(0, q.getTotal(), q.getAmount() == null ? 0 : q.getAmount(), 0), Activity::plus);
            }
        }
        for (MemberCount r : reviews) {
            if (only == null || only.contains(r.getMemberId())) {
                out.merge(r.getMemberId(), new Activity(0, 0, 0, r.getTotal()), Activity::plus);
            }
        }
        return out;
    }
}
