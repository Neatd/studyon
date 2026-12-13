package com.studyon.push;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;

import static org.hamcrest.Matchers.hasLength;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PushApiTest extends IntegrationTest {

    @Test
    void 공개키를_받아_구독하고_해제한다_푸시_서비스가_아닌_주소는_거절() throws Exception {
        String bearer = bearerOf("push@studyon.dev", "푸시");
        // 키를 따로 설정하지 않아도 서버가 만들어 둔다 (P-256 공개키 65바이트 → base64url 87자)
        mockMvc.perform(get("/api/push/config").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicKey", hasLength(87)))
                .andExpect(jsonPath("$.devices").value(0));

        KeyPair browser = WebPushCrypto.generateKeyPair();
        String p256dh = WebPushCrypto.b64(WebPushCrypto.rawPublic((ECPublicKey) browser.getPublic()));
        String auth = WebPushCrypto.b64(new byte[16]);
        String endpoint = "https://fcm.googleapis.com/fcm/send/test-device";

        mockMvc.perform(post("/api/push/subscriptions").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"%s\",\"p256dh\":\"%s\",\"auth\":\"%s\"}".formatted(endpoint, p256dh, auth)))
                .andExpect(status().isNoContent());
        // 같은 브라우저가 다시 구독해도 하나
        mockMvc.perform(post("/api/push/subscriptions").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"%s\",\"p256dh\":\"%s\",\"auth\":\"%s\"}".formatted(endpoint, p256dh, auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/push/config").header("Authorization", bearer)).andExpect(jsonPath("$.devices").value(1));

        mockMvc.perform(post("/api/push/subscriptions").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"https://169.254.169.254/x\",\"p256dh\":\"%s\",\"auth\":\"%s\"}".formatted(p256dh, auth)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PUSH_SUBSCRIPTION"));
        mockMvc.perform(post("/api/push/subscriptions").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"%s\",\"p256dh\":\"짧은키\",\"auth\":\"%s\"}".formatted(endpoint + "2", auth)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/push/subscriptions/remove").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"endpoint\":\"%s\"}".formatted(endpoint)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/push/config").header("Authorization", bearer)).andExpect(jsonPath("$.devices").value(0));
    }
}
