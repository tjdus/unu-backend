package sogang.cnu.backend.online_lecture;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OnlineLectureAccountRepository extends JpaRepository<OnlineLectureAccount, Long> {
    List<OnlineLectureAccount> findByLecture_IdAndActiveTrueOrderByIdAsc(Long lectureId);
}
