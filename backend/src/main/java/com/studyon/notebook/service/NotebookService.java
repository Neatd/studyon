package com.studyon.notebook.service;

import com.studyon.ai.AiQuota;
import com.studyon.ai.GeminiClient;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.notebook.domain.Extraction;
import com.studyon.notebook.domain.Notebook;
import com.studyon.notebook.domain.NotebookMessageRepository;
import com.studyon.notebook.domain.NotebookRepository;
import com.studyon.notebook.domain.NotebookSource;
import com.studyon.notebook.domain.NotebookSourceRepository;
import com.studyon.notebook.domain.SourceChunk;
import com.studyon.notebook.domain.SourceChunkRepository;
import com.studyon.notebook.domain.SourceType;
import com.studyon.notebook.service.NotebookDtos.AiStatus;
import com.studyon.notebook.service.NotebookDtos.NotebookDetail;
import com.studyon.notebook.service.NotebookDtos.NotebookRequest;
import com.studyon.notebook.service.NotebookDtos.NotebookSummary;
import com.studyon.notebook.service.NotebookDtos.SourceResponse;
import com.studyon.notebook.text.ImageFormat;
import com.studyon.notebook.text.PdfTextExtractor;
import com.studyon.notebook.text.TextChunker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class NotebookService {

    /** 노트북 하나에 담을 수 있는 전체 글자 수 (약 400쪽 분량). DB·검색 비용 상한 */
    static final int MAX_NOTEBOOK_CHARS = 800_000;

    private final NotebookRepository notebookRepository;
    private final NotebookSourceRepository sourceRepository;
    private final SourceChunkRepository chunkRepository;
    private final NotebookMessageRepository messageRepository;
    private final NotebookAccess access;
    private final PdfOcr pdfOcr;
    private final ImageOcr imageOcr;
    private final AiQuota aiQuota;
    private final GeminiClient gemini;
    private final AppProperties properties;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<NotebookSummary> list(Long memberId) {
        List<Notebook> notebooks = notebookRepository.findByMemberIdOrderByUpdatedAtDesc(memberId);
        return notebooks.stream()
                .map(n -> NotebookSummary.of(n, sourceRepository.countByNotebookId(n.getId())))
                .toList();
    }

    public NotebookSummary create(Long memberId, NotebookRequest request) {
        if (notebookRepository.countByMemberId(memberId) >= properties.ai().maxNotebooksPerMember()) {
            throw new BusinessException(ErrorCode.NOTEBOOK_LIMIT);
        }
        Notebook notebook = notebookRepository.save(new Notebook(memberId, request.title().trim(), emojiOrDefault(request.emoji())));
        return NotebookSummary.of(notebook, 0);
    }

    @Transactional(readOnly = true)
    public NotebookDetail detail(Long memberId, Long notebookId) {
        Notebook notebook = access.requireOwner(notebookId, memberId);
        List<SourceResponse> sources = sourceRepository.findByNotebookIdOrderByIdAsc(notebookId).stream()
                .map(SourceResponse::from).toList();
        return new NotebookDetail(notebook.getId(), notebook.getTitle(), notebook.getEmoji(), sources,
                aiStatus(memberId), notebook.getCreatedAt());
    }

    public AiStatus aiStatus(Long memberId) {
        AiQuota.Status s = aiQuota.status(memberId);
        return new AiStatus(s.aiAvailable() && s.remaining() > 0, s.remaining(), s.dailyLimit());
    }

    public NotebookSummary rename(Long memberId, Long notebookId, NotebookRequest request) {
        Notebook notebook = access.requireOwner(notebookId, memberId);
        notebook.rename(request.title().trim(), emojiOrDefault(request.emoji()));
        return NotebookSummary.of(notebook, sourceRepository.countByNotebookId(notebookId));
    }

    /** 노트북 삭제: 자료·채팅과 함께 이 노트북에서 만든 학습 자료도 지운다 (구독자가 정리) */
    public void delete(Long memberId, Long notebookId) {
        access.requireOwner(notebookId, memberId);
        events.publishEvent(new NotebookDeleted(notebookId));
        messageRepository.deleteByNotebookId(notebookId);
        chunkRepository.deleteByNotebookId(notebookId);
        sourceRepository.deleteAll(sourceRepository.findByNotebookIdOrderByIdAsc(notebookId));
        notebookRepository.deleteById(notebookId);
    }

    public record NotebookDeleted(Long notebookId) {
    }

    /** 회원 탈퇴: 모든 노트북과 그 안의 학습 자료 */
    public void deleteAllOf(Long memberId) {
        for (Notebook notebook : notebookRepository.findByMemberIdOrderByUpdatedAtDesc(memberId)) {
            delete(memberId, notebook.getId());
        }
    }

    public SourceResponse addPdf(Long memberId, Long notebookId, MultipartFile file) {
        Notebook notebook = access.requireOwner(notebookId, memberId);
        checkSourceLimit(notebookId);
        byte[] bytes = readPdf(file);

        AppProperties.Ai ai = properties.ai();
        PdfTextExtractor.Extracted extracted;
        try {
            extracted = PdfTextExtractor.extract(bytes, ai.maxPdfPages());
        } catch (PdfTextExtractor.UnreadablePdfException e) {
            throw unreadable(e.getMessage(), ai.maxPdfPages());
        }

        List<String> pages = extracted.pages();
        Extraction extraction = Extraction.TEXT;
        if (extracted.looksScanned()) {
            // 글자가 없는 스캔본: AI 가 있으면 읽어 오고(OCR), 없으면 안내
            if (pages.size() > PdfOcr.MAX_PAGES || !aiQuota.tryAcquire(memberId, "OCR")) {
                throw new BusinessException(ErrorCode.EMPTY_SOURCE, gemini.enabled()
                        ? "글자가 없는 스캔본이에요. 스캔본은 " + PdfOcr.MAX_PAGES + "쪽 이하일 때 AI 로 읽을 수 있어요 (오늘 AI 사용량이 남아 있어야 해요)."
                        : "글자가 없는 스캔본이에요. 텍스트를 복사할 수 있는 PDF 를 올리거나, 내용을 붙여 넣어 주세요.");
            }
            pages = pdfOcr.read(bytes).orElseThrow(() -> new BusinessException(ErrorCode.EMPTY_SOURCE,
                    "스캔본을 읽지 못했어요. 텍스트를 복사할 수 있는 PDF 를 올려주세요."));
            extraction = Extraction.OCR;
        }
        String title = titleOf(file.getOriginalFilename());
        return saveSource(notebook, title, SourceType.PDF, pages, true, extraction);
    }

    /** 사진: 한 번에 올리는 장수·크기. Gemini 요청 한 건(약 20MB, base64 로 1.33배)에 들어가도록 */
    static final int MAX_IMAGES = 10;
    static final long MAX_IMAGE_BYTES = 4L * 1024 * 1024;
    static final long MAX_IMAGES_TOTAL_BYTES = 12L * 1024 * 1024;

    /** 필기·교재 사진 → AI 가 글자를 읽어 자료로 저장 (사진 한 장 = 한 쪽). 원본 사진은 저장하지 않는다 */
    public SourceResponse addImages(Long memberId, Long notebookId, String title, List<MultipartFile> files) {
        Notebook notebook = access.requireOwner(notebookId, memberId);
        checkSourceLimit(notebookId);
        List<GeminiClient.InlineFile> images = readImages(files);
        if (!gemini.enabled() || !aiQuota.tryAcquire(memberId, "OCR")) {
            throw new BusinessException(ErrorCode.AI_REQUIRED, gemini.enabled()
                    ? "오늘 AI 사용량을 다 써서 사진을 읽을 수 없어요. 내일 다시 올리거나, 내용을 붙여 넣어 주세요."
                    : "사진 속 글자를 읽으려면 AI 가 필요해요. 내용을 텍스트로 붙여 넣어 주세요.");
        }
        List<String> pages = imageOcr.read(images).orElseThrow(() -> new BusinessException(ErrorCode.EMPTY_SOURCE,
                "사진에서 글자를 읽지 못했어요. 글자가 잘 보이게 밝은 곳에서 다시 찍어 주세요."));
        String name = title == null || title.isBlank()
                ? "사진 " + images.size() + "장 (" + LocalDate.now(clock) + ")"
                : title.trim();
        return saveSource(notebook, name.length() > 200 ? name.substring(0, 200) : name, SourceType.IMAGE, pages, true, Extraction.OCR);
    }

    public SourceResponse addText(Long memberId, Long notebookId, String title, String text) {
        Notebook notebook = access.requireOwner(notebookId, memberId);
        checkSourceLimit(notebookId);
        return saveSource(notebook, title.trim(), SourceType.TEXT, List.of(text), false, Extraction.PASTE);
    }

    public void deleteSource(Long memberId, Long notebookId, Long sourceId) {
        access.requireOwner(notebookId, memberId);
        NotebookSource source = sourceRepository.findByIdAndNotebookId(sourceId, notebookId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SOURCE_NOT_FOUND));
        chunkRepository.deleteBySourceId(sourceId);
        sourceRepository.delete(source);
    }

    /** 원문 확인: 인용을 눌렀을 때 해당 조각 전체를 보여준다 */
    @Transactional(readOnly = true)
    public Map<String, Object> chunk(Long memberId, Long notebookId, Long chunkId) {
        access.requireOwner(notebookId, memberId);
        SourceChunk chunk = chunkRepository.findById(chunkId)
                .filter(c -> c.getNotebookId().equals(notebookId))
                .orElseThrow(() -> new BusinessException(ErrorCode.SOURCE_NOT_FOUND));
        Map<Long, NotebookSource> sources = sourceRepository.findByNotebookIdOrderByIdAsc(notebookId).stream()
                .collect(Collectors.toMap(NotebookSource::getId, Function.identity()));
        NotebookSource source = sources.get(chunk.getSourceId());
        return Map.of("chunkId", chunk.getId(), "sourceTitle", source == null ? "" : source.getTitle(),
                "page", chunk.pageLabel(), "content", chunk.getContent());
    }

    private SourceResponse saveSource(Notebook notebook, String title, SourceType type, List<String> pages,
                                      boolean pageNumbered, Extraction extraction) {
        List<TextChunker.Chunk> chunks = TextChunker.chunk(pages, pageNumbered);
        int chars = chunks.stream().mapToInt(c -> c.content().length()).sum();
        if (chars < 20) {
            throw new BusinessException(ErrorCode.EMPTY_SOURCE);
        }
        int existing = sourceRepository.findByNotebookIdOrderByIdAsc(notebook.getId()).stream()
                .mapToInt(NotebookSource::getCharCount).sum();
        if (existing + chars > MAX_NOTEBOOK_CHARS) {
            throw new BusinessException(ErrorCode.SOURCE_LIMIT,
                    "노트북 하나에는 약 %,d자까지 담을 수 있어요. 자료를 나눠 새 노트북에 올려주세요.".formatted(MAX_NOTEBOOK_CHARS));
        }
        NotebookSource source = sourceRepository.save(new NotebookSource(notebook.getId(), title, type,
                pageNumbered ? pages.size() : 0, chars, extraction, LocalDateTime.now(clock)));
        List<SourceChunk> entities = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            TextChunker.Chunk c = chunks.get(i);
            entities.add(new SourceChunk(source.getId(), notebook.getId(), i, c.pageFrom(), c.pageTo(), c.content()));
        }
        chunkRepository.saveAll(entities);
        log.info("notebook_source_added notebook={} type={} extraction={} pages={} chars={} chunks={}",
                notebook.getId(), type, extraction, pages.size(), chars, chunks.size());
        return SourceResponse.from(source);
    }

    private void checkSourceLimit(Long notebookId) {
        if (sourceRepository.countByNotebookId(notebookId) >= properties.ai().maxSourcesPerNotebook()) {
            throw new BusinessException(ErrorCode.SOURCE_LIMIT);
        }
    }

    private static List<GeminiClient.InlineFile> readImages(List<MultipartFile> files) {
        if (files == null || files.isEmpty() || files.size() > MAX_IMAGES) {
            throw new BusinessException(ErrorCode.IMAGE_UPLOAD_INVALID);
        }
        long total = 0;
        List<GeminiClient.InlineFile> images = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file.isEmpty() || file.getSize() > MAX_IMAGE_BYTES) {
                throw new BusinessException(ErrorCode.IMAGE_UPLOAD_INVALID);
            }
            total += file.getSize();
            if (total > MAX_IMAGES_TOTAL_BYTES) {
                throw new BusinessException(ErrorCode.IMAGE_UPLOAD_INVALID);
            }
            try {
                byte[] bytes = file.getBytes();
                String mime = ImageFormat.mimeOf(bytes).orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_UPLOAD_INVALID));
                images.add(new GeminiClient.InlineFile(mime, bytes));
            } catch (IOException e) {
                throw new BusinessException(ErrorCode.IMAGE_UPLOAD_INVALID);
            }
        }
        return images;
    }

    private byte[] readPdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE);
        }
        if (file.getSize() > properties.ai().maxPdfMegabytes() * 1024L * 1024L) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        try {
            byte[] bytes = file.getBytes();
            // 확장자·Content-Type 은 바꿀 수 있으므로 파일 앞부분의 PDF 서명(%PDF)으로 확인한다
            if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF")) {
                throw new BusinessException(ErrorCode.UNSUPPORTED_FILE);
            }
            return bytes;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.UNREADABLE_PDF);
        }
    }

    private static BusinessException unreadable(String reason, int maxPages) {
        if (reason.startsWith("PAGES:")) {
            return new BusinessException(ErrorCode.UNREADABLE_PDF,
                    "PDF 가 %s쪽이에요. %d쪽까지 올릴 수 있어요. 필요한 부분만 나눠 올려주세요.".formatted(reason.substring(6), maxPages));
        }
        if (reason.equals("ENCRYPTED")) {
            return new BusinessException(ErrorCode.UNREADABLE_PDF, "암호가 걸린 PDF 예요. 암호를 풀고 다시 올려주세요.");
        }
        return new BusinessException(ErrorCode.UNREADABLE_PDF, "PDF 를 읽을 수 없어요. 파일이 손상되지 않았는지 확인해주세요.");
    }

    private static String titleOf(String filename) {
        if (filename == null || filename.isBlank()) {
            return "PDF 자료";
        }
        String name = filename.replaceAll("(?i)\\.pdf$", "").replaceAll("[\\\\/]", "").trim();
        return name.isEmpty() ? "PDF 자료" : name.substring(0, Math.min(200, name.length()));
    }

    private static String emojiOrDefault(String emoji) {
        return emoji == null || emoji.isBlank() ? "📘" : emoji.strip();
    }
}
