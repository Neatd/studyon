package com.studyon.examprep;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExamMockRepository extends JpaRepository<ExamMock, Long> {

    List<ExamMock> findByExamIdOrderByRoundAsc(Long examId);
}
