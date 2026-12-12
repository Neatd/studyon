package com.studyon.notebook.service;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.notebook.domain.Notebook;
import com.studyon.notebook.domain.NotebookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 노트북은 만든 사람만 볼 수 있다. 남의 노트북 id 는 "없음"으로 응답해 존재 여부도 숨긴다 */
@Component
@RequiredArgsConstructor
public class NotebookAccess {

    private final NotebookRepository notebookRepository;

    public Notebook requireOwner(Long notebookId, Long memberId) {
        return notebookRepository.findById(notebookId)
                .filter(n -> n.isOwner(memberId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTEBOOK_NOT_FOUND));
    }
}
