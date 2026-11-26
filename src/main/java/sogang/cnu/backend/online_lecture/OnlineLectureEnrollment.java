package sogang.cnu.backend.online_lecture;

import jakarta.persistence.*;
import lombok.*;
import sogang.cnu.backend.common.domain.BaseEntity;
import sogang.cnu.backend.user.User;

/** 회원이 예약할 수 있는 강의. 여기에 없는 강의는 목록에는 보이지만 예약할 수 없다. */
@Entity
@Table(
        name = "online_lecture_enrollments",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_online_lecture_enrollments_user_lecture",
                columnNames = {"user_id", "lecture_id"}
        )
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OnlineLectureEnrollment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id", nullable = false)
    private OnlineLecture lecture;
}
