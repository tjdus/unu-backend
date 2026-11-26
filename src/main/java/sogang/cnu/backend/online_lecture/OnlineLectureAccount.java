package sogang.cnu.backend.online_lecture;

import jakarta.persistence.*;
import lombok.*;
import sogang.cnu.backend.common.domain.BaseEntity;

/** 강의별 공용 수강 계정. 그날 그 강의를 예약한 회원에게만 보여준다. */
@Entity
@Table(
        name = "online_lecture_accounts",
        indexes = @Index(name = "idx_online_lecture_accounts_lecture", columnList = "lecture_id")
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OnlineLectureAccount extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id", nullable = false)
    private OnlineLecture lecture;

    @Column(nullable = false)
    private String loginId;

    @Column(nullable = false)
    private String loginPassword;

    private String courseUrl;

    @Column(columnDefinition = "text")
    private String note;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;
}
