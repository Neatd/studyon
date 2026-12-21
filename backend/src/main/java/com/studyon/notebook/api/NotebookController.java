package com.studyon.notebook.api;

import com.studyon.global.error.BusinessException;
import com.studyon.global.security.LoginMember;
import com.studyon.notebook.service.NotebookChatService.ChatSink;
import com.studyon.notebook.service.NotebookChatService;
import com.studyon.notebook.service.NotebookDtos.AskRequest;
import com.studyon.notebook.service.NotebookDtos.ChatMessage;
import com.studyon.notebook.service.NotebookDtos.NotebookDetail;
import com.studyon.notebook.service.NotebookDtos.NotebookRequest;
import com.studyon.notebook.service.NotebookDtos.NotebookSummary;
import com.studyon.notebook.service.NotebookDtos.SourceResponse;
import com.studyon.notebook.service.NotebookDtos.TextSourceRequest;
import com.studyon.notebook.service.NotebookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Tag(name = "Notebook", description = "AI 노트북: 내 자료 기반 질문·학습 자료 만들기")
@RestController
@RequestMapping("/api/notebooks")
@RequiredArgsConstructor
public class NotebookController {

    private static final Duration STREAM_TIMEOUT = Duration.ofMinutes(3);
    /** 스트리밍 답변은 대부분 AI 응답을 기다리는 시간이라 가상 스레드로 처리 */
    private static final ExecutorService streamExecutor = Executors.newVirtualThreadPerTaskExecutor();

    private final NotebookService notebookService;
    private final NotebookChatService chatService;

    @Operation(summary = "내 노트북 목록")
    @GetMapping
    public List<NotebookSummary> list(@LoginMember Long memberId) {
        return notebookService.list(memberId);
    }

    @Operation(summary = "노트북 만들기")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotebookSummary create(@LoginMember Long memberId, @Valid @RequestBody NotebookRequest request) {
        return notebookService.create(memberId, request);
    }

    @Operation(summary = "노트북 상세 (자료 목록, 오늘 남은 AI 사용량)")
    @GetMapping("/{id}")
    public NotebookDetail detail(@LoginMember Long memberId, @PathVariable Long id) {
        return notebookService.detail(memberId, id);
    }

    @Operation(summary = "노트북 이름 바꾸기")
    @PutMapping("/{id}")
    public NotebookSummary rename(@LoginMember Long memberId, @PathVariable Long id, @Valid @RequestBody NotebookRequest request) {
        return notebookService.rename(memberId, id, request);
    }

    @Operation(summary = "노트북 삭제", description = "자료·채팅·문제집·카드가 함께 지워진다")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginMember Long memberId, @PathVariable Long id) {
        notebookService.delete(memberId, id);
    }

    @Operation(summary = "PDF 올리기", description = "최대 15MB · 300쪽. 원본은 저장하지 않고 텍스트만 추출. 스캔본은 AI 로 읽음(30쪽 이하)")
    @PostMapping(value = "/{id}/sources/pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SourceResponse uploadPdf(@LoginMember Long memberId, @PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return notebookService.addPdf(memberId, id, file);
    }

    @Operation(summary = "사진 올리기", description = "필기·교재·문제집 사진 1~10장 (JPG·PNG·WEBP, 장당 4MB·합계 12MB). AI 가 글자를 읽어 자료로 저장, 원본 사진은 저장하지 않음")
    @PostMapping(value = "/{id}/sources/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SourceResponse uploadImages(@LoginMember Long memberId, @PathVariable Long id,
                                       @RequestPart("files") List<MultipartFile> files,
                                       @RequestParam(required = false) String title) {
        return notebookService.addImages(memberId, id, title, files);
    }

    @Operation(summary = "텍스트 붙여 넣기", description = "강의 노트, 웹 문서 등 (최대 20만 자)")
    @PostMapping("/{id}/sources/text")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceResponse addText(@LoginMember Long memberId, @PathVariable Long id, @Valid @RequestBody TextSourceRequest request) {
        return notebookService.addText(memberId, id, request.title(), request.text());
    }

    @Operation(summary = "자료 삭제")
    @DeleteMapping("/{id}/sources/{sourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSource(@LoginMember Long memberId, @PathVariable Long id, @PathVariable Long sourceId) {
        notebookService.deleteSource(memberId, id, sourceId);
    }

    @Operation(summary = "인용 원문 보기")
    @GetMapping("/{id}/chunks/{chunkId}")
    public Map<String, Object> chunk(@LoginMember Long memberId, @PathVariable Long id, @PathVariable Long chunkId) {
        return notebookService.chunk(memberId, id, chunkId);
    }

    @Operation(summary = "채팅 기록")
    @GetMapping("/{id}/messages")
    public List<ChatMessage> messages(@LoginMember Long memberId, @PathVariable Long id, @RequestParam(defaultValue = "50") int limit) {
        return chatService.history(memberId, id, limit);
    }

    @Operation(summary = "자료에 질문하기", description = "관련 조각을 찾아 자료에 근거해 답하고 [번호]로 출처를 단다. AI 를 못 쓰면 관련 구절을 보여준다")
    @PostMapping("/{id}/messages")
    public ChatMessage ask(@LoginMember Long memberId, @PathVariable Long id, @Valid @RequestBody AskRequest request) {
        return chatService.ask(memberId, id, request.question(), request.tutorMode());
    }

    @Operation(summary = "자료에 질문하기 (스트리밍)", description = """
            Server-Sent Events. `delta` {"t": "글 조각"} 가 여러 번 오고, 마지막에 `done` 으로 인용을 검증한 최종 메시지(ChatMessage)가 온다.
            실패하면 `error` {"code", "message"}. 연결을 끊으면 생성을 멈추고 거기까지의 답을 저장한다.""")
    @PostMapping("/{id}/messages/stream")
    public SseEmitter askStream(@LoginMember Long memberId, @PathVariable Long id, @Valid @RequestBody AskRequest request,
                                HttpServletResponse response) {
        chatService.requireOwner(memberId, id); // 스트림을 열기 전에 404
        // 프록시(nginx)가 모아 두지 말고 바로 흘려보내게
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT.toMillis());
        streamExecutor.execute(() -> {
            try {
                chatService.askStream(memberId, id, request.question(), request.tutorMode(), new ChatSink() {
                    @Override
                    public boolean delta(String text) {
                        return send(emitter, "delta", Map.of("t", text));
                    }

                    @Override
                    public void done(ChatMessage message) {
                        send(emitter, "done", message);
                    }
                });
            } catch (BusinessException e) {
                send(emitter, "error", Map.of("code", e.getErrorCode().name(), "message", e.getMessage()));
            } catch (RuntimeException e) {
                log.error("chat_stream_failed notebook={}", id, e);
                send(emitter, "error", Map.of("code", "INTERNAL_ERROR", "message", "답변을 만들지 못했어요. 잠시 후 다시 시도해 주세요."));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    /** 클라이언트가 떠났으면 false */
    private static boolean send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | IllegalStateException e) {
            return false;
        }
    }
}
