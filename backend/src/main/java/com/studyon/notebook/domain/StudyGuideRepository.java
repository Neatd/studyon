package com.studyon.notebook.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StudyGuideRepository extends JpaRepository<StudyGuide, Long> {

    Optional<StudyGuide> findFirstByNotebookIdOrderByIdDesc(Long notebookId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StudyGuide g where g.notebookId = :notebookId")
    void deleteByNotebookId(@Param("notebookId") Long notebookId);
}
