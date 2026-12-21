package com.studyon.together;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TogetherSessionRepository extends JpaRepository<TogetherSession, Long> {

    Optional<TogetherSession> findFirstByStudyIdOrderByIdDesc(Long studyId);
}
