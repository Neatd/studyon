package com.studyon.notebook.text;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ImageFormatTest {

    static byte[] withPrefix(int... prefix) {
        byte[] b = new byte[32];
        for (int i = 0; i < prefix.length; i++) {
            b[i] = (byte) prefix[i];
        }
        return b;
    }

    @Test
    void 파일_서명으로_형식을_판별한다() {
        assertThat(ImageFormat.mimeOf(withPrefix(0xFF, 0xD8, 0xFF, 0xE0))).contains("image/jpeg");
        assertThat(ImageFormat.mimeOf(withPrefix(0x89, 'P', 'N', 'G', 0x0D, 0x0A))).contains("image/png");
        assertThat(ImageFormat.mimeOf(withPrefix('R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P'))).contains("image/webp");
        // RIFF 인데 WAVE (오디오)
        assertThat(ImageFormat.mimeOf(withPrefix('R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'A', 'V', 'E'))).isEmpty();
        assertThat(ImageFormat.mimeOf("%PDF-1.7 hello world".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(ImageFormat.mimeOf(new byte[3])).isEmpty();
        assertThat(ImageFormat.mimeOf(null)).isEmpty();
    }
}
