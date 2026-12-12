package com.studyon.notebook.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotebookSourceRepository extends JpaRepository<NotebookSource, Long> {

    List<NotebookSource> findByNotebookIdOrderByIdAsc(Long notebookId);

    Optional<NotebookSource> findByIdAndNotebookId(Long id, Long notebookId);

    long countByNotebookId(Long notebookId);
}
