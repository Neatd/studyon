package com.studyon.notebook;

import com.studyon.notebook.text.MindMap;
import com.studyon.notebook.text.MindMap.Node;
import com.studyon.notebook.text.OfflineKit;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MindMapTest {

    @Test
    void AI_트리는_깊이와_중복과_빈_주제를_정리한다() {
        Map<String, Object> json = Map.of("topic", "데이터베이스", "children", List.of(
                Map.of("topic", "트랜잭션", "children", List.of(Map.of("topic", "ACID"), Map.of("topic", "ACID"), Map.of("topic", " "))),
                Map.of("topic", "인덱스", "children", List.of(Map.of("topic", "B-Tree", "children", List.of(
                        Map.of("topic", "노드", "children", List.of(Map.of("topic", "너무 깊음"))))))),
                "문자열은 무시"));

        Node root = MindMap.fromJson(json).orElseThrow();

        assertThat(root.children()).extracting(Node::topic).containsExactly("트랜잭션", "인덱스");
        assertThat(root.children().get(0).children()).extracting(Node::topic).containsExactly("ACID");
        Node deepest = root.children().get(1).children().get(0).children().get(0);
        assertThat(deepest.topic()).isEqualTo("노드");
        assertThat(deepest.children()).isEmpty(); // 깊이 3까지만
    }

    @Test
    void 큰_갈래가_2개_미만이면_쓰지_않는다() {
        assertThat(MindMap.fromJson(Map.of("topic", "주제", "children", List.of(Map.of("topic", "하나"))))).isEmpty();
        assertThat(MindMap.fromJson("JSON 이 아님")).isEmpty();
    }

    @Test
    void 저장_형식으로_썼다가_그대로_읽는다() {
        Node root = new Node("운영체제", List.of(
                new Node("교착상태", List.of(new Node("상호 배제", List.of()))),
                new Node("스케줄링", List.of())));
        assertThat(MindMap.deserialize(MindMap.serialize(root))).contains(root);
        // 부모 없이 깊이가 튀는 줄·형식이 틀린 줄은 건너뛴다
        assertThat(MindMap.deserialize("0\tA\n2\t튐\n1\tB\n잘못된 줄\n")).contains(new Node("A", List.of(new Node("B", List.of()))));
        assertThat(MindMap.deserialize(null)).isEmpty();
    }

    @Test
    void AI_없이는_핵심어와_정의_문장에_함께_나오는_핵심어로_만든다() {
        Node root = MindMap.offline("운영체제", List.of(
                new OfflineKit.Keyword("교착상태", 3, 0, "교착상태는 상호 배제와 점유 대기가 함께 있을 때 생긴다."),
                new OfflineKit.Keyword("상호 배제", 2, 0, "상호 배제는 자원을 한 번에 하나만 쓰게 한다."),
                new OfflineKit.Keyword("점유 대기", 1, 0, "점유 대기는 자원을 쥔 채 다른 자원을 기다린다.")));

        assertThat(root.topic()).isEqualTo("운영체제");
        assertThat(root.children().getFirst().children()).extracting(Node::topic).containsExactly("상호 배제", "점유 대기");
    }
}
