package sogang.cnu.backend.online_lecture;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OnlineLectureRepository extends JpaRepository<OnlineLecture, Long> {
    List<OnlineLecture> findByActiveTrueOrderBySortOrderAscNameAsc();

    Optional<OnlineLecture> findByName(String name);

    List<OnlineLecture> findByNameIn(Collection<String> names);
}
