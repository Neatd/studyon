package com.studyon.post.api;

import com.studyon.global.common.PageResponse;
import com.studyon.global.common.Pages;
import com.studyon.global.security.LoginMember;
import com.studyon.post.dto.PostDtos.FeedItem;
import com.studyon.post.dto.PostDtos.PostDetail;
import com.studyon.post.dto.PostDtos.PostRequest;
import com.studyon.post.dto.PostDtos.PostSummary;
import com.studyon.post.service.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Post", description = "스터디 게시판")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    @Operation(summary = "스터디 게시글 목록 (멤버 전용)")
    @GetMapping("/studies/{studyId}/posts")
    public PageResponse<PostSummary> list(@PathVariable Long studyId,
                                          @LoginMember Long memberId,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "15") int size) {
        return postService.list(studyId, memberId, Pages.newestFirst(page, size, "createdAt"));
    }

    @Operation(summary = "게시글 작성")
    @PostMapping("/studies/{studyId}/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public PostDetail create(@PathVariable Long studyId,
                             @LoginMember Long memberId,
                             @Valid @RequestBody PostRequest request) {
        return postService.create(studyId, memberId, request);
    }

    @Operation(summary = "내 스터디들의 최신 글 (피드)")
    @GetMapping("/posts/feed")
    public PageResponse<FeedItem> feed(@LoginMember Long memberId,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "10") int size) {
        return postService.feed(memberId, Pages.newestFirst(page, size, "createdAt"));
    }

    @Operation(summary = "게시글 상세")
    @GetMapping("/posts/{postId}")
    public PostDetail get(@PathVariable Long postId, @LoginMember Long memberId) {
        return postService.get(postId, memberId);
    }

    @Operation(summary = "게시글 수정 (작성자)")
    @PatchMapping("/posts/{postId}")
    public PostDetail update(@PathVariable Long postId,
                             @LoginMember Long memberId,
                             @Valid @RequestBody PostRequest request) {
        return postService.update(postId, memberId, request);
    }

    @Operation(summary = "게시글 삭제 (작성자 또는 스터디장)")
    @DeleteMapping("/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long postId, @LoginMember Long memberId) {
        postService.delete(postId, memberId);
    }
}
