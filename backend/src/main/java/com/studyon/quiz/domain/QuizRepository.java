package com.studyon.quiz.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    List<Quiz> findByNotebookIdOrderByIdDesc(Long notebookId);

    List<Quiz> findByMemberId(Long memberId);
}
