package com.studyon.notebook;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 사진 자료: 형식·개수·크기 검사와 AI 가 없을 때의 안내 (테스트 환경에는 Gemini 키가 없다) */
class ImageSourceApiTest extends IntegrationTest {

    /** PNG 서명 + 아무 바이트 (서버는 서명만 보고 AI 에 넘기므로 실제 이미지일 필요는 없다) */
    static byte[] png() {
        byte[] b = new byte[64];
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(sig, 0, b, 0, sig.length);
        return b;
    }

    @Test
    void 사진은_서명으로_검사하고_AI_가_없으면_붙여넣기로_안내한다() throws Exception {
        String bearer = bearerOf("img-owner@studyon.dev", "사진러");
        long notebookId = createNotebook(bearer);

        // 확장자만 jpg 인 텍스트 파일
        mockMvc.perform(upload(notebookId, bearer).file(new MockMultipartFile("files", "note.jpg", "image/jpeg", "not an image at all".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_INVALID"));

        // 11장은 한도 초과
        MockMultipartHttpServletRequestBuilder many = upload(notebookId, bearer);
        for (int i = 0; i < 11; i++) {
            many.file(new MockMultipartFile("files", "p" + i + ".png", "image/png", png()));
        }
        mockMvc.perform(many).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_INVALID"));

        // 형식은 맞지만 AI 키가 없음
        mockMvc.perform(upload(notebookId, bearer).file(new MockMultipartFile("files", "page1.png", "image/png", png())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_REQUIRED"))
                .andExpect(jsonPath("$.detail").value(containsString("붙여 넣어")));
    }

    @Test
    void 남의_노트북에는_올릴_수_없다() throws Exception {
        long notebookId = createNotebook(bearerOf("img-a@studyon.dev", "주인"));
        String other = bearerOf("img-b@studyon.dev", "남의사람");
        mockMvc.perform(upload(notebookId, other).file(new MockMultipartFile("files", "p.png", "image/png", png())))
                .andExpect(status().isNotFound());
    }

    private MockMultipartHttpServletRequestBuilder upload(long notebookId, String bearer) {
        MockMultipartHttpServletRequestBuilder b = multipart("/api/notebooks/" + notebookId + "/sources/images");
        b.header("Authorization", bearer);
        return b;
    }

    private long createNotebook(String bearer) throws Exception {
        String body = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"사진 노트\",\"emoji\":\"📷\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
