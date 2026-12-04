package sogang.cnu.backend.recruitment;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sogang.cnu.backend.recruitment.dto.RecruitmentCompletionMessageResponseDto;
import sogang.cnu.backend.recruitment.dto.RecruitmentResponseDto;

import java.util.UUID;

@RestController
@RequestMapping("/api/public/recruitments")
@RequiredArgsConstructor
public class RecruitmentPublicController {
    private final RecruitmentService recruitmentService;

    @GetMapping("/active" )
    public ResponseEntity<RecruitmentResponseDto> getActiveRecruitment() {
        return ResponseEntity.ok(withoutAuditors(recruitmentService.getActiveRecruitment()));
    }

    // 홈 배너용. active 플래그가 아니라 startAt/endAt 기준으로 가장 가까운 모집 1건을 반환한다.
    @GetMapping("/closest")
    public ResponseEntity<RecruitmentResponseDto> getClosestRecruitment() {
        return ResponseEntity.ok(withoutAuditors(recruitmentService.getClosestRecruitment()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RecruitmentResponseDto> getRecruitment(@PathVariable UUID id) {
        return ResponseEntity.ok(withoutAuditors(recruitmentService.getPublicRecruitment(id)));
    }

    @GetMapping("/{id}/completion-message")
    public ResponseEntity<RecruitmentCompletionMessageResponseDto> getCompletionMessage(
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(recruitmentService.getCompletionMessage(id));
    }

    // 비로그인 공개 응답에는 운영진(작성자·수정자) 정보를 내보내지 않는다.
    private static RecruitmentResponseDto withoutAuditors(RecruitmentResponseDto dto) {
        if (dto != null) {
            dto.setCreatedBy(null);
            dto.setModifiedBy(null);
        }
        return dto;
    }
}
