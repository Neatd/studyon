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
}
