package com.studyon.post.dto;

import com.studyon.post.domain.Post;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class PostDtos {

    private PostDtos() {
    }

    public record PostRequest(
            @NotBlank @Size(max = 100) String title,
            @NotBlank @Size(max = 10000) String content
    ) {
    }

    public record AuthorResponse(Long id, String nickname) {
    }

    public record PostSummary(
            Long id,
            Long studyId,
            String title,
            String preview,
            AuthorResponse author,
            LocalDateTime createdAt
    ) {
        public static PostSummary from(Post post) {
            String content = post.getContent();
            String preview = content.length() > 80 ? content.substring(0, 80) + "…" : content;
            return new PostSummary(post.getId(), post.getStudy().getId(), post.getTitle(), preview,
                    new AuthorResponse(post.getAuthor().getId(), post.getAuthor().getNickname()), post.getCreatedAt());
        }
    }

    /** 피드용: 어떤 스터디의 글인지 이름까지 */
    public record FeedItem(
            Long id,
            Long studyId,
            String studyName,
            String title,
            String preview,
            AuthorResponse author,
            LocalDateTime createdAt
    ) {
        public static FeedItem from(Post post) {
            PostSummary s = PostSummary.from(post);
            return new FeedItem(s.id(), s.studyId(), post.getStudy().getName(), s.title(), s.preview(), s.author(), s.createdAt());
        }
    }

    public record PostDetail(
            Long id,
            Long studyId,
            String studyName,
            String title,
            String content,
            AuthorResponse author,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            boolean editable,
            boolean deletable
    ) {
        public static PostDetail of(Post post, boolean editable, boolean deletable) {
            return new PostDetail(post.getId(), post.getStudy().getId(), post.getStudy().getName(),
                    post.getTitle(), post.getContent(),
                    new AuthorResponse(post.getAuthor().getId(), post.getAuthor().getNickname()),
                    post.getCreatedAt(), post.getUpdatedAt(), editable, deletable);
        }
    }
}
