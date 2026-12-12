package com.studyon.notebook.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotebookRepository extends JpaRepository<Notebook, Long> {

    List<Notebook> findByMemberIdOrderByUpdatedAtDesc(Long memberId);

    long countByMemberId(Long memberId);
}
