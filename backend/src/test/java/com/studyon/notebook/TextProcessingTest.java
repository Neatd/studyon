package com.studyon.notebook;

import com.studyon.notebook.text.Bm25Index;
import com.studyon.notebook.text.OfflineKit;
import com.studyon.notebook.text.TextChunker;
import com.studyon.notebook.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class TextProcessingTest {

    public static final List<String> DB_NOTES = List.of(
            "트랜잭션은 데이터베이스의 상태를 변화시키는 논리적 작업 단위이다. 트랜잭션은 원자성, 일관성, 격리성, 지속성을 만족해야 한다. 원자성은 트랜잭션의 연산이 모두 반영되거나 전혀 반영되지 않아야 한다는 성질이다.",
            "격리성은 동시에 실행되는 트랜잭션들이 서로의 연산에 끼어들지 못하게 하는 성질이다. 지속성은 완료된 트랜잭션의 결과가 영구적으로 반영되어야 한다는 성질이다. 교착상태는 두 트랜잭션이 서로의 잠금을 기다리는 상황이다.",
            "정규화는 데이터의 중복을 줄이고 이상 현상을 막기 위해 릴레이션을 분해하는 과정이다. 제1정규형은 모든 속성이 원자값을 가지는 상태이다. 인덱스는 검색 속도를 높이기 위한 자료구조로 주로 B-Tree 를 사용한다. 인덱스는 삽입과 삭제 비용을 늘린다.",
            "뷰는 하나 이상의 테이블로부터 유도된 가상 테이블이다. 뷰는 보안과 편의를 위해 사용한다. 정규화를 지나치게 하면 조인이 많아져 성능이 떨어질 수 있다.");

    @Test
    void 한글은_조사가_붙어도_검색되도록_두_글자_조각으로_나누고_다른_문자와의_경계에서_자른다() {
        assertThat(Tokenizer.tokens("트랜잭션은 ACID를 보장한다")).contains("트랜", "랜잭", "잭션", "acid").doesNotContain("d를");
    }

    @Test
    void BM25_는_질문과_관련된_조각을_먼저_찾는다() {
        Bm25Index index = new Bm25Index(DB_NOTES);
        assertThat(index.search("인덱스가 뭐야?", 2).getFirst().index()).isEqualTo(2);
        assertThat(index.search("격리성", 2)).extracting(Bm25Index.Hit::index).contains(0, 1);
        assertThat(index.search("동시에 실행되는 트랜잭션끼리 끼어들지 못하게", 1).getFirst().index()).isEqualTo(1);
        assertThat(index.search("양자역학", 3)).isEmpty();
    }

    @Test
    void 긴_텍스트는_1000자_안팎으로_나누고_쪽_번호를_기억한다() {
        String page1 = String.join(" ", DB_NOTES.subList(0, 2)).repeat(6);
        String page2 = String.join(" ", DB_NOTES.subList(2, 4)).repeat(6);
        List<TextChunker.Chunk> chunks = TextChunker.chunk(List.of(page1, page2), true);

        assertThat(chunks).hasSizeGreaterThan(2);
        assertThat(chunks).allMatch(c -> c.content().length() <= TextChunker.TARGET + 400);
        assertThat(chunks.getFirst().pageFrom()).isEqualTo(1);
        assertThat(chunks.getLast().pageTo()).isEqualTo(2);
    }

    @Test
    void PDF_줄바꿈은_공백으로_문단_구분은_그대로_둔다() {
        assertThat(TextChunker.normalize("데이터\n베이스는   중요하다.\n\n다음 문단")).isEqualTo("데이터 베이스는 중요하다.\n\n다음 문단");
    }

    @Test
    void AI_없이도_핵심어와_빈칸_문제를_자료_문장으로_만든다() {
        List<OfflineKit.Keyword> keywords = OfflineKit.keywords(DB_NOTES, 6);
        assertThat(keywords).extracting(OfflineKit.Keyword::word).contains("트랜잭션", "격리성", "정규화")
                .doesNotContain("사용한다", "성질");
        assertThat(keywords.stream().filter(k -> k.word().equals("격리성")).findFirst().orElseThrow().sentence())
                .startsWith("격리성은");

        List<OfflineKit.Cloze> questions = OfflineKit.clozeQuestions(DB_NOTES, 3, 1);
        assertThat(questions).hasSize(3).allSatisfy(q -> {
            assertThat(q.question()).contains("_____");
            assertThat(q.choices()).hasSize(4).contains(q.answer()).doesNotHaveDuplicates();
        });
    }
}
