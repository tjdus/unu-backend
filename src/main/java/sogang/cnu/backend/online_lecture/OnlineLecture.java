package sogang.cnu.backend.online_lecture;

import jakarta.persistence.*;
import lombok.*;
import sogang.cnu.backend.common.domain.BaseEntity;

/** 인강 예약에서 고를 수 있는 강의 하나. 강의마다 공용 수강 계정을 시간 단위로 나눠 쓴다. */
@Entity
@Table(
        name = "online_lectures",
        uniqueConstraints = @UniqueConstraint(name = "uk_online_lectures_name", columnNames = "name")
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OnlineLecture extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String category;

    /** 난이도. 현재 값은 초급 / 중급 */
    private String level;

    @Column(columnDefinition = "text")
    private String description;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @Builder.Default
    @Column(nullable = false)
    private int sortOrder = 0;
}
