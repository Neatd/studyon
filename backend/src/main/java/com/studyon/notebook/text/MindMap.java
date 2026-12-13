package com.studyon.notebook.text;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 자료의 개념 구조를 나무 모양으로 (NotebookLM 의 마인드맵처럼).
 * - AI 가 준 트리는 그대로 믿지 않고 깊이·가지 수·글자 수를 잘라 화면이 깨지지 않게 한다
 * - AI 가 없으면 핵심어와 그 정의 문장에 함께 나오는 핵심어로 규칙 기반 트리를 만든다
 * - 저장은 "깊이\t주제" 줄 목록 (JSON 라이브러리 없이 읽고 쓰기 쉽게)
 */
public final class MindMap {

    public static final int MAX_DEPTH = 3;
    public static final int MAX_CHILDREN = 7;
    public static final int MAX_NODES = 60;
    public static final int MAX_TOPIC = 40;

    private MindMap() {
    }

    public record Node(String topic, List<Node> children) {
        public int size() {
            return 1 + children.stream().mapToInt(Node::size).sum();
        }
    }

    /** AI JSON({"topic", "children": [...]})을 검증해 트리로. 큰 갈래가 2개 미만이면 쓸모없다고 보고 empty */
    public static Optional<Node> fromJson(Object json) {
        int[] budget = {MAX_NODES};
        Node root = node(json, 0, budget);
        return root == null || root.children().size() < 2 ? Optional.empty() : Optional.of(root);
    }

    private static Node node(Object json, int depth, int[] budget) {
        if (!(json instanceof Map<?, ?> map) || budget[0] <= 0) {
            return null;
        }
        String topic = topic(map.get("topic"));
        if (topic == null) {
            return null;
        }
        budget[0]--;
        List<Node> children = new ArrayList<>();
        if (depth < MAX_DEPTH && map.get("children") instanceof List<?> list) {
            Set<String> seen = new LinkedHashSet<>();
            for (Object child : list) {
                if (children.size() >= MAX_CHILDREN) {
                    break;
                }
                Node c = node(child, depth + 1, budget);
                if (c != null && seen.add(c.topic())) {
                    children.add(c);
                }
            }
        }
        return new Node(topic, List.copyOf(children));
    }

    private static String topic(Object value) {
        if (!(value instanceof String s)) {
            return null;
        }
        String t = s.replace('\n', ' ').replace('\t', ' ').strip();
        if (t.isEmpty()) {
            return null;
        }
        return t.length() > MAX_TOPIC ? t.substring(0, MAX_TOPIC - 1) + "…" : t;
    }

    /**
     * 규칙 기반: 가운데는 노트북 제목, 큰 갈래는 중요도 상위 핵심어,
     * 각 갈래의 세부는 그 핵심어를 정의하는 문장에 함께 나오는 다른 핵심어 (개념 사이의 연결).
     */
    public static Node offline(String title, List<OfflineKit.Keyword> keywords) {
        List<OfflineKit.Keyword> branches = keywords.stream().limit(6).toList();
        List<Node> children = new ArrayList<>();
        for (OfflineKit.Keyword branch : branches) {
            List<Node> leaves = new ArrayList<>();
            for (OfflineKit.Keyword other : keywords) {
                if (leaves.size() >= 3) {
                    break;
                }
                if (!other.word().equals(branch.word()) && branch.sentence().contains(other.word())) {
                    leaves.add(new Node(other.word(), List.of()));
                }
            }
            children.add(new Node(branch.word(), List.copyOf(leaves)));
        }
        String root = topic(title);
        return new Node(root == null ? "내 자료" : root, List.copyOf(children));
    }

    public static String serialize(Node root) {
        StringBuilder sb = new StringBuilder();
        write(root, 0, sb);
        return sb.toString().strip();
    }

    private static void write(Node node, int depth, StringBuilder sb) {
        sb.append(depth).append('\t').append(node.topic()).append('\n');
        node.children().forEach(c -> write(c, depth + 1, sb));
    }

    /** 저장된 줄 목록을 트리로 (형식이 틀린 줄은 건너뜀). 없으면 empty */
    public static Optional<Node> deserialize(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        // 각 깊이의 "지금 채우는 자식 목록"을 스택으로
        List<List<Node>> stack = new ArrayList<>();
        List<String> topics = new ArrayList<>();
        List<Node> roots = new ArrayList<>();
        stack.add(roots);
        for (String line : text.split("\n")) {
            String[] kv = line.split("\t", 2);
            if (kv.length != 2 || kv[1].isBlank()) {
                continue;
            }
            int depth;
            try {
                depth = Integer.parseInt(kv[0].strip());
            } catch (NumberFormatException e) {
                continue;
            }
            if (depth < 0 || depth > stack.size() - 1) {
                continue; // 부모 없이 깊이가 튀는 줄
            }
            while (stack.size() > depth + 1) {
                close(stack, topics);
            }
            stack.add(new ArrayList<>());
            topics.add(kv[1].strip());
        }
        while (stack.size() > 1) {
            close(stack, topics);
        }
        return roots.isEmpty() ? Optional.empty() : Optional.of(roots.getFirst());
    }

    private static void close(List<List<Node>> stack, List<String> topics) {
        List<Node> children = stack.removeLast();
        String topic = topics.removeLast();
        stack.getLast().add(new Node(topic, List.copyOf(children)));
    }
}
