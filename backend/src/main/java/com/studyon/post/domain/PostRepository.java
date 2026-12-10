package com.studyon.post.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PostRepository extends JpaRepository<Post, Long> {

    @EntityGraph(attributePaths = "author")
    Page<Post> findByStudyId(Long studyId, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "study"})
    Optional<Post> findWithAuthorById(Long id);

    /**
     * 내가 가입한 모든 스터디의 최신 글 (홈 화면 피드)
     */
    @Query(value = """
            select p from Post p join fetch p.author join fetch p.study
            where p.study.id in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
            """,
            countQuery = """
            select count(p) from Post p
            where p.study.id in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
            """)
    Page<Post> findFeed(@Param("memberId") Long memberId, Pageable pageable);

    @Modifying(clearAutomatically = true)
    @Query("delete from Post p where p.study.id = :studyId")
    void deleteAllByStudyId(@Param("studyId") Long studyId);

    @Modifying(clearAutomatically = true)
    @Query("delete from Post p where p.author.id = :authorId")
    void deleteAllByAuthorId(@Param("authorId") Long authorId);
}
