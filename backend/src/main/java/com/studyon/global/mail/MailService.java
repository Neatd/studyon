package com.studyon.global.mail;

import com.studyon.global.config.AppProperties;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 메일 발송.
 * - MAIL_HOST 가 설정되어 있으면 SMTP 로 보낸다 (Gmail 앱 비밀번호, Amazon SES, Resend 등 아무 SMTP)
 * - 비어 있으면 실제로 보내지 않고 내용을 로그로 남긴다 → 로컬 개발/0원 운영에서도 기능이 깨지지 않는다
 * 발송 실패가 사용자 요청 전체를 실패시키지 않도록 예외는 기록만 한다.
 */
@Slf4j
@Service
public class MailService {

    private final JavaMailSender sender;
    private final String from;
    private final MeterRegistry meterRegistry;

    public MailService(ObjectProvider<JavaMailSender> sender,
                       @Value("${spring.mail.host:}") String host,
                       AppProperties properties,
                       MeterRegistry meterRegistry) {
        this.sender = StringUtils.hasText(host) ? sender.getIfAvailable() : null;
        this.from = properties.mail().from();
        this.meterRegistry = meterRegistry;
    }

    public boolean smtpEnabled() {
        return sender != null;
    }

    public void send(String to, String subject, String text) {
        if (sender == null) {
            log.info("[메일 미발송: MAIL_HOST 미설정] to={} subject={}\n{}", to, subject, text);
            meterRegistry.counter("studyon.mail", "result", "logged").increment();
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            sender.send(message);
            meterRegistry.counter("studyon.mail", "result", "sent").increment();
        } catch (MailException e) {
            log.warn("메일 발송 실패 to={} subject={}", to, subject, e);
            meterRegistry.counter("studyon.mail", "result", "failure").increment();
        }
    }
}
