package com.studyon.global.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 파라미터에 붙이면 Access Token 의 회원 id(Long) 를 주입한다.
 *
 * <pre>
 * public MemberResponse me(@LoginMember Long memberId) { ... }
 * public StudyDetail get(@LoginMember(required = false) Long memberId) { ... } // 비로그인 허용
 * </pre>
 *
 * (기존 코드는 모든 컨트롤러에서 request.getSession(false) → getAttribute → null 체크를 반복했고,
 * 체크를 빠뜨린 곳에서 NullPointerException 이 났음)
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface LoginMember {

    boolean required() default true;
}
