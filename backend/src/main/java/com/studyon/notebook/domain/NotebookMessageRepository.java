package com.studyon.notebook.domain;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotebookMessageRepository extends JpaRepository<NotebookMessage, Long> {

    /** 최근 메시지부터 (화면에서는 뒤집어서 보여준다) */
    List<NotebookMessage> findByNotebookIdOrderByIdDesc(Long notebookId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from NotebookMessage m where m.notebookId = :notebookId")
    void deleteByNotebookId(@Param("notebookId") Long notebookId);

    /** 게임(배지): 내 노트북에서 튜터 모드로 받은 답변 수 */
    @Query("""
            select count(m) from NotebookMessage m, Notebook n
            where m.notebookId = n.id and n.memberId = :memberId and m.mode = 'TUTOR'
            """)
    long countTutorReplies(@Param("memberId") Long memberId);
}
