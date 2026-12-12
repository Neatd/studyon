package com.studyon.notebook.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SourceChunkRepository extends JpaRepository<SourceChunk, Long> {

    List<SourceChunk> findByNotebookIdOrderBySourceIdAscSeqAsc(Long notebookId);

    List<SourceChunk> findByNotebookIdAndSourceIdInOrderBySourceIdAscSeqAsc(Long notebookId, Collection<Long> sourceIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SourceChunk c where c.sourceId = :sourceId")
    void deleteBySourceId(@Param("sourceId") Long sourceId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SourceChunk c where c.notebookId = :notebookId")
    void deleteByNotebookId(@Param("notebookId") Long notebookId);
}
