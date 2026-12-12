package com.studyon.notebook.domain;

/** 텍스트를 어떻게 얻었는지 */
public enum Extraction {
    TEXT,   // PDF 에 들어 있는 텍스트 (PDFBox)
    OCR,    // 스캔본이라 AI(Gemini)가 읽음
    PASTE   // 사용자가 붙여 넣은 텍스트
}
