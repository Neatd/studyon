package com.studyon.video;

import com.studyon.global.security.LoginMember;
import com.studyon.video.VideoTokenService.VideoTokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Video", description = "화상 스터디방")
@RestController
@RequiredArgsConstructor
public class VideoController {

    private final VideoTokenService videoTokenService;

    @Operation(summary = "화상 스터디방 입장 토큰 발급 (스터디 멤버 전용)")
    @PostMapping("/api/studies/{studyId}/video-token")
    public VideoTokenResponse issue(@PathVariable Long studyId, @LoginMember Long memberId) {
        return videoTokenService.issue(studyId, memberId);
    }
}
