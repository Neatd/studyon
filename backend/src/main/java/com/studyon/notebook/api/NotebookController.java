package com.studyon.notebook.api;

import com.studyon.global.security.LoginMember;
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
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

import java.util.List;
import java.util.Map;

@Tag(name = "Notebook", description = "AI 노트북: 내 자료 기반 질문·학습 자료 만들기")
@RestController
@RequestMapping("/api/notebooks")
@RequiredArgsConstructor
public class NotebookController {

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
        return chatService.ask(memberId, id, request.question());
    }
}
