package sogang.cnu.backend.common.mapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sogang.cnu.backend.common.domain.dto.AuditorDto;
import sogang.cnu.backend.user.UserRepository;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UserAuditorMapper {

    private final UserRepository userRepository;

    public AuditorDto toAuditorDto(String auditorId) {
        if (auditorId == null) return null;
        try {
            UUID id = UUID.fromString(auditorId);
            return userRepository.findById(id)
                    .map(user -> AuditorDto.builder()
                            .id(user.getId())
                            .name(user.getName())
                            .githubId(user.getGithubId())
                            .build())
                    .orElseGet(() -> AuditorDto.builder()
                            .id(id)
                            .build());
        } catch (IllegalArgumentException e) {
            // UUID가 아닌 감사값(예: 시스템 작업)은 표시 이름으로만 내려준다.
            return AuditorDto.builder()
                    .name(auditorId)
                    .build();
        }
    }
}
