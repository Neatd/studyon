package com.studyon.push;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PushRulesTest {

    @Test
    void 실제_브라우저_푸시_서비스_주소만_받는다() {
        assertThat(PushEndpoints.allowed("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(PushEndpoints.allowed("https://updates.push.services.mozilla.com/wpush/v2/abc")).isTrue();
        assertThat(PushEndpoints.allowed("https://web.push.apple.com/QGx")).isTrue();
        assertThat(PushEndpoints.allowed("https://wns2-par02p.notify.windows.com/w/?token=x")).isTrue();
        // 서버를 이용해 내부망·다른 사이트를 찌르는 주소 (SSRF)
        assertThat(PushEndpoints.allowed("http://fcm.googleapis.com/fcm/send/abc")).isFalse();
        assertThat(PushEndpoints.allowed("https://localhost/push")).isFalse();
        assertThat(PushEndpoints.allowed("https://169.254.169.254/latest/meta-data")).isFalse();
        assertThat(PushEndpoints.allowed("https://evilfcm.googleapis.com.attacker.com/x")).isFalse();
        assertThat(PushEndpoints.allowed("https://notfcm.googleapis.com.evil/x")).isFalse();
        assertThat(PushEndpoints.allowed("https://fcm.googleapis.com:8443/x")).isFalse();
        assertThat(PushEndpoints.allowed("https://user@fcm.googleapis.com/x")).isFalse();
        assertThat(PushEndpoints.allowed(null)).isFalse();
    }

    @Test
    void 푸시_내용은_JSON_으로_이스케이프한다() {
        assertThat(new PushMessage("제목 \"따옴표\"", "줄\n바꿈", null, null).toJson())
                .isEqualTo("{\"title\":\"제목 \\\"따옴표\\\"\",\"body\":\"줄\\n바꿈\",\"link\":\"/\",\"tag\":\"studyon\"}");
    }

    static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    static final LocalDate FROM = TODAY.minusDays(59);

    @Test
    void 연속_기록이_있는데_오늘_안_했으면_끊기기_전에_알린다() {
        Map<LocalDate, Long> days = Map.of(TODAY.minusDays(1), 1800L, TODAY.minusDays(2), 1200L);
        PushMessage m = StudyReminder.compose(days, FROM, TODAY, 3).orElseThrow();
        assertThat(m.title()).contains("2일 연속");
        assertThat(m.body()).contains("복습 카드 3장");
        assertThat(m.link()).isEqualTo("/focus");
    }

    @Test
    void 오늘_이미_했으면_보내지_않고_연속이_없으면_복습_카드가_많을_때만() {
        assertThat(StudyReminder.compose(Map.of(TODAY, 900L, TODAY.minusDays(1), 900L), FROM, TODAY, 20)).isEmpty();
        assertThat(StudyReminder.compose(Map.of(), FROM, TODAY, 2)).isEmpty();
        assertThat(StudyReminder.compose(Map.of(), FROM, TODAY, 8)).get()
                .extracting(PushMessage::link).isEqualTo("/review");
    }
}
