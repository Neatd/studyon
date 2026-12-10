package com.studyon.study.service;

import java.security.SecureRandom;
import java.util.Locale;

/** 초대 코드: 헷갈리는 문자(0/O, 1/I/L)를 뺀 8자리. 32^8 ≈ 1조 가지라 추측하기 어렵다 */
public final class InviteCodes {

    private static final char[] ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCodes() {
    }

    public static String generate() {
        char[] code = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            code[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(code);
    }

    /** 사용자가 소문자나 공백을 섞어 입력해도 찾을 수 있게 */
    public static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }
}
