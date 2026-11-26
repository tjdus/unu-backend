package sogang.cnu.backend.online_lecture;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OnlineLectureEnrollmentRepository extends JpaRepository<OnlineLectureEnrollment, Long> {
    /** 회원이 예약할 수 있는 활성 강의 ID */
    @Query("""
            SELECT e.lecture.id FROM OnlineLectureEnrollment e
            WHERE e.user.id = :userId AND e.lecture.active = true
            """)
    List<Long> findActiveLectureIdsByUserId(@Param("userId") UUID userId);
}
