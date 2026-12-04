package sogang.cnu.backend.common.domain.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

/**
 * 게시물·기록의 작성자/수정자 표시용 정보.
 * 공개 API에도 그대로 나가므로 로그인 아이디(username)·학번 같은 개인정보는 넣지 않는다.
 */
@Getter
@Setter
@Builder
public class AuditorDto {
    private UUID id;
    private String name;
    private String githubId;
}
