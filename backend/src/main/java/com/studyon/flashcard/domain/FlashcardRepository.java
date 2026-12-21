package com.studyon.flashcard.domain;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface FlashcardRepository extends JpaRepository<Flashcard, Long> {

    List<Flashcard> findByMemberIdAndDueAtLessThanEqualOrderByDueAtAsc(Long memberId, LocalDateTime now, Pageable pageable);

    List<Flashcard> findByMemberIdAndNotebookIdAndDueAtLessThanEqualOrderByDueAtAsc(Long memberId, Long notebookId,
                                                                                  LocalDateTime now, Pageable pageable);

    long countByMemberIdAndNotebookIdAndDueAtLessThanEqual(Long memberId, Long notebookId, LocalDateTime now);

    long countByMemberIdAndDueAtLessThanEqual(Long memberId, LocalDateTime now);

    long countByMemberId(Long memberId);

    List<Flashcard> findByMemberIdAndNotebookIdOrderByIdDesc(Long memberId, Long notebookId);

    List<Flashcard> findByMemberIdAndSourceQuestionIdIn(Long memberId, java.util.Collection<Long> sourceQuestionIds);

    Optional<Flashcard> findByMemberIdAndSourceQuestionId(Long memberId, Long sourceQuestionId);

    Optional<Flashcard> findByIdAndMemberId(Long id, Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Flashcard f where f.notebookId = :notebookId")
    void deleteByNotebookId(@Param("notebookId") Long notebookId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Flashcard f where f.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);
}
