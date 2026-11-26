package sogang.cnu.backend.online_lecture;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OnlineLectureReservationRepository extends JpaRepository<OnlineLectureReservation, Long> {

    @Query("""
            SELECT r FROM OnlineLectureReservation r JOIN FETCH r.lecture
            WHERE r.user.id = :userId
            ORDER BY r.resDate, r.resTime
            """)
    List<OnlineLectureReservation> findAllByUserIdWithLecture(@Param("userId") UUID userId);

    @Query("""
            SELECT r FROM OnlineLectureReservation r JOIN FETCH r.lecture
            WHERE r.user.id = :userId AND r.resDate BETWEEN :from AND :to
            """)
    List<OnlineLectureReservation> findByUserIdBetween(
            @Param("userId") UUID userId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );

    /** 다른 회원이 이미 잡은 칸을 확인하려고 강의·날짜 범위의 예약을 모두 가져온다. */
    @Query("""
            SELECT r FROM OnlineLectureReservation r JOIN FETCH r.lecture JOIN FETCH r.user
            WHERE r.lecture.id IN :lectureIds AND r.resDate IN :dates
            """)
    List<OnlineLectureReservation> findByLectureIdsAndDates(
            @Param("lectureIds") Collection<Long> lectureIds,
            @Param("dates") Collection<LocalDate> dates
    );

    @Query("""
            SELECT r.resTime FROM OnlineLectureReservation r
            WHERE r.lecture.id = :lectureId AND r.resDate = :date
            ORDER BY r.resTime
            """)
    List<String> findReservedTimes(@Param("lectureId") Long lectureId, @Param("date") LocalDate date);

    boolean existsByUser_IdAndLecture_IdAndResDate(UUID userId, Long lectureId, LocalDate resDate);

    @Modifying
    @Query("DELETE FROM OnlineLectureReservation r WHERE r.user.id = :userId AND r.id IN :ids")
    int deleteOwned(@Param("userId") UUID userId, @Param("ids") Collection<Long> ids);

    @Query("""
            SELECT r FROM OnlineLectureReservation r JOIN FETCH r.lecture JOIN FETCH r.user
            WHERE r.resDate = :date
            ORDER BY r.resTime, r.lecture.name
            """)
    List<OnlineLectureReservation> findAllOnDateForAdmin(@Param("date") LocalDate date);

    @Query("""
            SELECT r FROM OnlineLectureReservation r JOIN FETCH r.lecture JOIN FETCH r.user
            WHERE r.resDate >= :from
            ORDER BY r.resDate, r.resTime
            """)
    List<OnlineLectureReservation> findAllFromForAdmin(@Param("from") LocalDate from);
}
