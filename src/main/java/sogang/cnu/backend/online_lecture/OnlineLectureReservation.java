package sogang.cnu.backend.online_lecture;

import jakarta.persistence.*;
import lombok.*;
import sogang.cnu.backend.common.domain.BaseEntity;
import sogang.cnu.backend.user.User;

import java.time.LocalDate;

/**
 * 강의 하나의 30분 칸 하나. 공용 계정을 나눠 쓰므로 강의·날짜·시간마다 한 명만 예약할 수 있고,
 * 이 규칙은 유니크 제약으로 DB에서도 강제한다.
 */
@Entity
@Table(
        name = "online_lecture_reservations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_online_lecture_reservations_slot",
                columnNames = {"lecture_id", "res_date", "res_time"}
        ),
        indexes = @Index(name = "idx_online_lecture_reservations_user_date", columnList = "user_id, res_date")
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OnlineLectureReservation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lecture_id", nullable = false)
    private OnlineLecture lecture;

    @Column(name = "res_date", nullable = false)
    private LocalDate resDate;

    /** "HH:00" 또는 "HH:30" */
    @Column(name = "res_time", nullable = false, length = 5)
    private String resTime;
}
