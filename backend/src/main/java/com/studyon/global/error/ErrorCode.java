package com.studyon.global.error;

import org.springframework.http.HttpStatus;

/**
 * 서비스 전체에서 쓰는 에러 코드
 * 프론트는 HTTP 상태 코드 + code 문자열로 분기하고, detail 은 사용자에게 그대로 보여줄 수 있다.
 */
public enum ErrorCode {

    // 공통
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많아요. 잠시 후 다시 시도해주세요."),

    // 인증
    AUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 일치하지 않습니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해주세요."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    INVALID_RESET_TOKEN(HttpStatus.BAD_REQUEST, "비밀번호 재설정 링크가 만료되었거나 이미 사용되었어요. 다시 요청해주세요."),

    // 회원
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
    WRONG_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 일치하지 않습니다."),
    LEADER_CANNOT_WITHDRAW(HttpStatus.CONFLICT, "다른 멤버가 있는 스터디의 스터디장은 탈퇴할 수 없습니다. 스터디를 먼저 정리해주세요."),

    // 스터디
    STUDY_NOT_FOUND(HttpStatus.NOT_FOUND, "스터디를 찾을 수 없습니다."),
    ALREADY_JOINED(HttpStatus.CONFLICT, "이미 가입한 스터디입니다."),
    STUDY_FULL(HttpStatus.CONFLICT, "스터디 정원이 가득 찼습니다."),
    NOT_STUDY_MEMBER(HttpStatus.FORBIDDEN, "스터디 멤버만 이용할 수 있습니다."),
    NOT_STUDY_LEADER(HttpStatus.FORBIDDEN, "스터디장만 할 수 있습니다."),
    LEADER_CANNOT_LEAVE(HttpStatus.CONFLICT, "스터디장은 스터디를 탈퇴할 수 없습니다. 스터디를 삭제해주세요."),
    INVALID_INVITE(HttpStatus.NOT_FOUND, "초대 링크가 올바르지 않거나 만료되었어요. 스터디원에게 새 링크를 요청해주세요."),
    INVALID_WEEKLY_GOAL(HttpStatus.BAD_REQUEST, "주간 목표는 1시간 ~ 70시간 사이로 정해주세요."),
    MAX_MEMBERS_TOO_SMALL(HttpStatus.BAD_REQUEST, "정원은 현재 인원보다 적을 수 없습니다."),

    // 게시글
    POST_NOT_FOUND(HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다."),
    NOT_POST_AUTHOR(HttpStatus.FORBIDDEN, "작성자만 수정할 수 있습니다."),

    // 학습 기록
    INVALID_STUDY_LOG(HttpStatus.BAD_REQUEST, "학습 기록 시간이 올바르지 않습니다."),

    // 과목 / 시험
    SUBJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "과목을 찾을 수 없습니다."),
    DUPLICATE_SUBJECT(HttpStatus.CONFLICT, "같은 이름의 과목이 이미 있어요."),
    SUBJECT_LIMIT(HttpStatus.BAD_REQUEST, "과목은 20개까지 만들 수 있어요."),
    EXAM_NOT_FOUND(HttpStatus.NOT_FOUND, "시험 일정을 찾을 수 없습니다."),
    EXAM_LIMIT(HttpStatus.BAD_REQUEST, "다가오는 시험은 10개까지 등록할 수 있어요."),
    EXAM_IN_PAST(HttpStatus.BAD_REQUEST, "지난 날짜로는 시험을 등록할 수 없어요."),
    EXAM_NO_NOTEBOOK(HttpStatus.BAD_REQUEST, "먼저 이 시험 범위의 AI 노트북을 골라 주세요."),
    EXAM_OVER(HttpStatus.BAD_REQUEST, "이미 지난 시험이에요."),

    // 알림
    NOTIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다."),

    // 신고
    ALREADY_REPORTED(HttpStatus.CONFLICT, "이미 신고했어요. 운영자가 확인하고 있어요."),
    CANNOT_REPORT_OWN(HttpStatus.BAD_REQUEST, "내가 만든 글이나 스터디는 신고할 수 없어요."),
    REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "신고를 찾을 수 없습니다."),

    // AI 노트북
    NOTEBOOK_NOT_FOUND(HttpStatus.NOT_FOUND, "노트북을 찾을 수 없습니다."),
    SOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "자료를 찾을 수 없습니다."),
    NOTEBOOK_LIMIT(HttpStatus.BAD_REQUEST, "노트북을 더 만들 수 없어요."),
    SOURCE_LIMIT(HttpStatus.BAD_REQUEST, "이 노트북에는 자료를 더 올릴 수 없어요."),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "파일이 너무 커요. 15MB 이하의 PDF 를 올려주세요."),
    UNSUPPORTED_FILE(HttpStatus.BAD_REQUEST, "PDF 파일만 올릴 수 있어요."),
    UNREADABLE_PDF(HttpStatus.BAD_REQUEST, "PDF 를 읽을 수 없어요."),
    EMPTY_SOURCE(HttpStatus.BAD_REQUEST, "자료에서 읽을 수 있는 글자가 없어요."),
    IMAGE_UPLOAD_INVALID(HttpStatus.BAD_REQUEST, "사진은 JPG·PNG·WEBP 로 한 번에 10장, 장당 4MB · 합계 12MB 까지 올릴 수 있어요."),
    AI_REQUIRED(HttpStatus.BAD_REQUEST, "이 기능은 AI 가 필요해요. 오늘 AI 사용량이 남아 있는지 확인해 주세요."),
    NO_SOURCES(HttpStatus.BAD_REQUEST, "먼저 노트북에 자료를 올려주세요."),
    QUIZ_NOT_FOUND(HttpStatus.NOT_FOUND, "문제집을 찾을 수 없습니다."),
    FLASHCARD_NOT_FOUND(HttpStatus.NOT_FOUND, "카드를 찾을 수 없습니다."),
    QUIZ_GENERATION_FAILED(HttpStatus.BAD_REQUEST, "자료가 너무 짧아 문제를 만들지 못했어요. 자료를 더 올려주세요."),
    INVALID_PUSH_SUBSCRIPTION(HttpStatus.BAD_REQUEST, "지원하지 않는 푸시 구독이에요. 브라우저를 최신으로 업데이트해 주세요."),
    QUIZ_ALREADY_SHARED(HttpStatus.CONFLICT, "이미 이 스터디에 공유한 문제집이에요."),
    NOT_QUIZ_SHARER(HttpStatus.FORBIDDEN, "공유한 사람이나 스터디장만 공유를 해제할 수 있어요."),

    // 게임·챌린지
    CHALLENGE_NOT_FOUND(HttpStatus.NOT_FOUND, "챌린지를 찾을 수 없어요."),
    TOO_MANY_CHALLENGES(HttpStatus.CONFLICT, "진행 중인 챌린지는 스터디당 3개까지예요."),
    NOT_CHALLENGE_OWNER(HttpStatus.FORBIDDEN, "만든 사람이나 스터디장만 챌린지를 지울 수 있어요."),

    // 계정 보안
    TWO_FACTOR_INVALID_CODE(HttpStatus.BAD_REQUEST, "코드가 맞지 않아요. 인증 앱의 6자리 코드(또는 복구 코드)를 다시 확인해 주세요."),
    TWO_FACTOR_CHALLENGE_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인 시간이 지났어요. 처음부터 다시 로그인해 주세요."),
    TWO_FACTOR_ALREADY_ENABLED(HttpStatus.CONFLICT, "2단계 인증이 이미 켜져 있어요."),
    TWO_FACTOR_NOT_ENABLED(HttpStatus.BAD_REQUEST, "2단계 인증이 꺼져 있어요."),
    TWO_FACTOR_SETUP_REQUIRED(HttpStatus.BAD_REQUEST, "먼저 QR 코드를 받아 인증 앱에 등록해 주세요."),
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "이미 로그아웃된 기기예요."),

    // 함께 집중
    TOGETHER_ALREADY_RUNNING(HttpStatus.CONFLICT, "이미 함께 집중이 진행 중이에요. 들어가서 같이 해요!"),
    TOGETHER_NOT_RUNNING(HttpStatus.NOT_FOUND, "진행 중인 함께 집중이 없어요."),
    NOT_TOGETHER_HOST(HttpStatus.FORBIDDEN, "시작한 사람이나 스터디장만 멈출 수 있어요."),

    // AI 코치
    COACH_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘은 리포트를 더 만들 수 없어요. 내일 다시 시도해주세요."),
    COACH_NOT_ENOUGH_DATA(HttpStatus.BAD_REQUEST, "최근 7일 학습 기록이 있어야 리포트를 만들 수 있어요.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
