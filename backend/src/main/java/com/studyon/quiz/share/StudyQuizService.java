package com.studyon.quiz.share;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.notification.service.NotificationEvents.QuizShared;
import com.studyon.quiz.domain.Difficulty;
import com.studyon.quiz.domain.Quiz;
import com.studyon.quiz.domain.QuizAttempt;
import com.studyon.quiz.domain.QuizAttemptAnswer;
import com.studyon.quiz.domain.QuizAttemptAnswerRepository;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.quiz.domain.QuizQuestion;
import com.studyon.quiz.domain.QuizQuestionRepository;
import com.studyon.quiz.domain.QuizRepository;
import com.studyon.quiz.service.QuizService;
import com.studyon.quiz.share.StudyQuizRanking.Attempt;
import com.studyon.quiz.share.StudyQuizRanking.Entry;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.service.StudyAccess;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 문제집을 스터디에 공유하고 함께 풀기.
 * - 공유: 내가 만든 문제집을, 내가 멤버인 스터디에. 스터디원에게 알림.
 * - 풀기 권한: 공유된 스터디의 멤버 (QuizService.viewable)
 * - 순위: 첫 도전 점수 기준, 문제별 정답률은 직접 풀어 본 사람에게만 (안 푼 사람에게 어떤 문제가 어려운지 미리 알려주지 않게)
 */
@Service
@RequiredArgsConstructor
@Transactional
public class StudyQuizService {

    static final int MAX_MESSAGE = 200;

    private final StudyQuizRepository studyQuizRepository;
    private final StudyAccess studyAccess;
    private final StudyMemberRepository studyMemberRepository;
    private final QuizService quizService;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public record ShareRequest(@NotNull Long quizId, @Size(max = MAX_MESSAGE) String message) {
    }

    public record SharedQuiz(Long quizId, String title, Difficulty difficulty, int questionCount, Long sharedById,
                             String sharedByNickname, String message, LocalDateTime sharedAt, int solvedMembers,
                             int memberCount, Integer averagePercent, Integer myFirstPercent, Integer myBestPercent,
                             boolean canUnshare) {
    }

    public record RankEntry(int rank, Long memberId, String nickname, int firstPercent, int bestPercent, int attempts,
                            LocalDateTime firstAt, boolean me) {
    }

    public record QuestionStat(Long questionId, int seq, String question, int correctPercent, int solvedCount) {
    }

    public record Leaderboard(Long studyId, String studyName, Long quizId, String quizTitle, int questionCount,
                              int memberCount, boolean solved, Integer averagePercent, List<RankEntry> ranking,
                              List<QuestionStat> questions) {
    }

    public record ShareTarget(Long studyId, String studyName, boolean shared) {
    }

    public SharedQuiz share(Long memberId, Long studyId, ShareRequest request) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        Quiz quiz = quizService.requireOwned(memberId, request.quizId());
        if (studyQuizRepository.existsByStudyIdAndQuizId(studyId, quiz.getId())) {
            throw new BusinessException(ErrorCode.QUIZ_ALREADY_SHARED);
        }
        String message = request.message() == null || request.message().isBlank() ? null : request.message().strip();
        StudyQuiz saved = studyQuizRepository.save(new StudyQuiz(studyId, quiz.getId(), memberId, message, LocalDateTime.now(clock)));
        Study study = membership.getStudy();
        Member me = membership.getMember();
        events.publishEvent(new QuizShared(studyId, study.getName(), quiz.getId(), quiz.getTitle(), quiz.getQuestionCount(),
                memberId, me.getNickname()));
        return list(memberId, studyId).stream().filter(s -> s.quizId().equals(saved.getQuizId())).findFirst().orElseThrow();
    }

    /** 공유 해제: 공유한 사람 또는 스터디장. 이미 푼 기록은 각자에게 남는다 (다만 다시 열 수는 없음) */
    public void unshare(Long memberId, Long studyId, Long quizId) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        StudyQuiz shared = studyQuizRepository.findByStudyIdAndQuizId(studyId, quizId)
                .orElseThrow(() -> new BusinessException(ErrorCode.QUIZ_NOT_FOUND));
        if (!shared.getSharedBy().equals(memberId) && !membership.isLeader()) {
            throw new BusinessException(ErrorCode.NOT_QUIZ_SHARER);
        }
        studyQuizRepository.delete(shared);
    }

    @Transactional(readOnly = true)
    public List<SharedQuiz> list(Long memberId, Long studyId) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        List<StudyQuiz> shared = studyQuizRepository.findByStudyIdOrderBySharedAtDescIdDesc(studyId);
        if (shared.isEmpty()) {
            return List.of();
        }
        List<StudyMember> members = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId);
        Map<Long, String> nicknames = nicknames(members);
        List<Long> quizIds = shared.stream().map(StudyQuiz::getQuizId).toList();
        Map<Long, Quiz> quizzes = quizRepository.findAllById(quizIds).stream().collect(Collectors.toMap(Quiz::getId, Function.identity()));
        // 지금 스터디원의 풀이만 센다 (나간 사람 제외)
        Map<Long, List<Attempt>> attempts = attemptRepository.findByQuizIdInAndMemberIdInOrderByIdAsc(quizIds, nicknames.keySet()).stream()
                .collect(Collectors.groupingBy(QuizAttempt::getQuizId, Collectors.mapping(StudyQuizService::toAttempt, Collectors.toList())));

        List<SharedQuiz> result = new ArrayList<>();
        for (StudyQuiz sq : shared) {
            Quiz quiz = quizzes.get(sq.getQuizId());
            if (quiz == null) {
                continue;
            }
            List<Entry> ranking = StudyQuizRanking.rank(attempts.getOrDefault(quiz.getId(), List.of()));
            Entry mine = ranking.stream().filter(e -> e.memberId().equals(memberId)).findFirst().orElse(null);
            result.add(new SharedQuiz(quiz.getId(), quiz.getTitle(), quiz.getDifficulty(), quiz.getQuestionCount(),
                    sq.getSharedBy(), nicknames.getOrDefault(sq.getSharedBy(), "(나간 멤버)"), sq.getMessage(), sq.getSharedAt(),
                    ranking.size(), members.size(), average(ranking),
                    mine == null ? null : mine.firstPercent(), mine == null ? null : mine.bestPercent(),
                    sq.getSharedBy().equals(memberId) || membership.isLeader()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Leaderboard leaderboard(Long memberId, Long studyId, Long quizId) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        if (!studyQuizRepository.existsByStudyIdAndQuizId(studyId, quizId)) {
            throw new BusinessException(ErrorCode.QUIZ_NOT_FOUND);
        }
        Quiz quiz = quizRepository.findById(quizId).orElseThrow(() -> new BusinessException(ErrorCode.QUIZ_NOT_FOUND));
        List<StudyMember> members = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId);
        Map<Long, String> nicknames = nicknames(members);
        List<Attempt> attempts = attemptRepository.findByQuizIdAndMemberIdInOrderByIdAsc(quizId, nicknames.keySet()).stream()
                .map(StudyQuizService::toAttempt).toList();
        List<Entry> ranking = StudyQuizRanking.rank(attempts);
        boolean solved = ranking.stream().anyMatch(e -> e.memberId().equals(memberId));

        List<QuestionStat> stats = List.of();
        if (solved) {
            List<QuizQuestion> questions = questionRepository.findByQuizIdOrderBySeqAsc(quizId);
            Map<Long, List<QuizAttemptAnswer>> byQuestion = answerRepository.findByAttemptIdIn(StudyQuizRanking.firstAttemptIds(attempts)).stream()
                    .collect(Collectors.groupingBy(QuizAttemptAnswer::getQuestionId));
            stats = questions.stream().map(q -> {
                List<QuizAttemptAnswer> answers = byQuestion.getOrDefault(q.getId(), List.of());
                long correct = answers.stream().filter(QuizAttemptAnswer::isCorrect).count();
                return new QuestionStat(q.getId(), q.getSeq(), q.getQuestion(),
                        StudyQuizRanking.percent((int) correct, answers.size()), answers.size());
            }).toList();
        }
        return new Leaderboard(studyId, membership.getStudy().getName(), quizId, quiz.getTitle(), quiz.getQuestionCount(),
                members.size(), solved, average(ranking),
                ranking.stream().map(e -> new RankEntry(e.rank(), e.memberId(), nicknames.get(e.memberId()), e.firstPercent(),
                        e.bestPercent(), e.attempts(), e.firstAt(), e.memberId().equals(memberId))).toList(),
                stats);
    }

    /** 공유 대화상자: 내가 가입한 스터디마다 이 문제집이 공유됐는지 */
    @Transactional(readOnly = true)
    public List<ShareTarget> targets(Long memberId, Long quizId) {
        quizService.requireOwned(memberId, quizId);
        Set<Long> sharedStudyIds = studyQuizRepository.findByQuizId(quizId).stream().map(StudyQuiz::getStudyId).collect(Collectors.toSet());
        return studyMemberRepository.findByMemberId(memberId, PageRequest.of(0, 100)).getContent().stream()
                .map(StudyMember::getStudy)
                .map(s -> new ShareTarget(s.getId(), s.getName(), sharedStudyIds.contains(s.getId())))
                .toList();
    }

    private static Map<Long, String> nicknames(List<StudyMember> members) {
        return members.stream().collect(Collectors.toMap(sm -> sm.getMember().getId(), sm -> sm.getMember().getNickname(), (a, b) -> a));
    }

    private static Attempt toAttempt(QuizAttempt a) {
        return new Attempt(a.getId(), a.getMemberId(), a.getScore(), a.getTotal(), a.getCreatedAt());
    }

    private static Integer average(List<Entry> ranking) {
        return ranking.isEmpty() ? null : (int) Math.round(ranking.stream().mapToInt(Entry::firstPercent).average().orElse(0));
    }
}
