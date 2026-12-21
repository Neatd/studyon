package com.studyon.quiz;

import com.studyon.quiz.domain.QuestionType;
import com.studyon.quiz.service.FeedbackCodec;
import com.studyon.quiz.service.FeedbackCodec.Feedback;
import com.studyon.quiz.service.FeedbackCodec.Practice;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FeedbackCodecTest {

    @Test
    void 줄바꿈과_탭이_있어도_그대로_저장하고_읽는다() {
        Feedback f = new Feedback("'공유 잠금'과 헷갈렸어요.\n두 잠금은 동시에 걸 수 있는지가 달라요.", "근거: \\ 배타 잠금은 하나만", "읽기는 공유, 쓰기는 배타",
                new Practice(QuestionType.MULTIPLE_CHOICE, "다음 중 쓰기에 거는 잠금은?", List.of("공유 잠금", "배타 잠금", "의도 잠금", "갱신 잠금"),
                        "배타 잠금", null), "AI");

        assertThat(FeedbackCodec.read(FeedbackCodec.write(f))).contains(f);
    }

    @Test
    void 연습_문제가_없거나_형식이_깨졌으면_없는_대로() {
        Feedback noPractice = new Feedback("진단", null, null, null, "OFFLINE");
        assertThat(FeedbackCodec.read(FeedbackCodec.write(noPractice))).contains(noPractice);
        assertThat(FeedbackCodec.read(null)).isEmpty();
        assertThat(FeedbackCodec.read("엉뚱한 값")).isEmpty();
    }
}
