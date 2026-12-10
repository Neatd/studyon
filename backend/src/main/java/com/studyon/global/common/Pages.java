package com.studyon.global.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * 페이지 요청 생성 유틸
 * 클라이언트가 보낸 sort 파라미터를 그대로 쿼리에 넣지 않고, 서버가 정한 정렬만 사용한다.
 * (임의의 필드명으로 정렬을 요청하면 500 에러가 나는 문제 방지)
 */
public final class Pages {

    private static final int MAX_SIZE = 50;

    private Pages() {
    }

    public static Pageable of(int page, int size, Sort sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        return PageRequest.of(safePage, safeSize, sort);
    }

    public static Pageable newestFirst(int page, int size, String property) {
        return of(page, size, Sort.by(Sort.Direction.DESC, property).and(Sort.by(Sort.Direction.DESC, "id")));
    }
}
