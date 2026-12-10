package com.studyon.post.service;

import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.PostCreated;
import com.studyon.post.domain.Post;
import com.studyon.post.domain.PostRepository;
import com.studyon.post.dto.PostDtos.FeedItem;
import com.studyon.post.dto.PostDtos.PostDetail;
import com.studyon.post.dto.PostDtos.PostRequest;
import com.studyon.post.dto.PostDtos.PostSummary;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.service.StudyAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 스터디 게시판
 * 권한 규칙: 읽기/쓰기 = 스터디 멤버, 수정 = 작성자, 삭제 = 작성자 또는 스터디장
 * (기존 코드는 가입하지 않은 스터디에도 글을 쓸 수 있었고, 수정/삭제 API 가 없었음)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PostService {

    private final PostRepository postRepository;
    private final MemberRepository memberRepository;
    private final StudyAccess studyAccess;
    private final ApplicationEventPublisher events;

    public PageResponse<PostSummary> list(Long studyId, Long memberId, Pageable pageable) {
        studyAccess.requireMember(studyId, memberId);
        return PageResponse.of(postRepository.findVisibleByStudyId(studyId, memberId, pageable), PostSummary::from);
    }

    public PageResponse<FeedItem> feed(Long memberId, Pageable pageable) {
        return PageResponse.of(postRepository.findFeed(memberId, pageable), FeedItem::from);
    }

    @Transactional
    public PostDetail create(Long studyId, Long memberId, PostRequest request) {
        StudyMember membership = studyAccess.requireMember(studyId, memberId);
        Post post = postRepository.save(new Post(
                membership.getStudy(),
                memberRepository.getReferenceById(memberId),
                request.title().trim(),
                request.content()));
        events.publishEvent(new PostCreated(membership.getStudy().getId(), membership.getStudy().getName(), post.getId(),
                memberId, membership.getMember().getNickname(), post.getTitle()));
        return get(post.getId(), memberId);
    }

    public PostDetail get(Long postId, Long memberId) {
        Post post = findPost(postId);
        StudyMember membership = studyAccess.requireMember(post.getStudy().getId(), memberId);
        boolean author = post.isAuthor(memberId);
        if (post.isHidden() && !author) {
            throw new BusinessException(ErrorCode.POST_NOT_FOUND); // 숨긴 글은 작성자만 볼 수 있다
        }
        return PostDetail.of(post, author, author || membership.isLeader());
    }

    @Transactional
    public PostDetail update(Long postId, Long memberId, PostRequest request) {
        Post post = findPost(postId);
        studyAccess.requireMember(post.getStudy().getId(), memberId);
        if (!post.isAuthor(memberId)) {
            throw new BusinessException(ErrorCode.NOT_POST_AUTHOR);
        }
        post.edit(request.title().trim(), request.content());
        return get(postId, memberId);
    }

    @Transactional
    public void delete(Long postId, Long memberId) {
        Post post = findPost(postId);
        StudyMember membership = studyAccess.requireMember(post.getStudy().getId(), memberId);
        if (!post.isAuthor(memberId) && !membership.isLeader()) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
        postRepository.delete(post);
    }

    private Post findPost(Long postId) {
        return postRepository.findWithAuthorById(postId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POST_NOT_FOUND));
    }
}
