package sogang.cnu.backend.online_lecture;

import org.junit.jupiter.api.Test;
import sogang.cnu.backend.common.exception.BadRequestException;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Plan;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Slot;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Target;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OnlineLectureReservationRulesTest {

    private static final long A = 1L;
    private static final long B = 2L;
    // 2026-11-25(수) 10:10
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 25, 10, 10);
    private static final LocalDate TODAY = NOW.toLocalDate();
    private static final LocalDate FRIDAY = LocalDate.of(2026, 11, 27);

    @Test
    void replacesOnlyTheTargetLectureAndDate() {
        var existing = List.of(slot(A, FRIDAY, "10:00"), slot(A, FRIDAY, "10:30"), slot(B, FRIDAY, "13:00"));

        Plan plan = plan(Set.of(target(A, FRIDAY)), Set.of(slot(A, FRIDAY, "10:30"), slot(A, FRIDAY, "11:00")), existing);

        assertThat(plan.toInsert()).containsExactly(slot(A, FRIDAY, "11:00"));
        assertThat(plan.toDelete()).containsExactly(slot(A, FRIDAY, "10:00"));
    }

    @Test
    void emptyCartDeletesEverythingForTheTarget() {
        Plan plan = plan(Set.of(target(A, FRIDAY)), Set.of(), List.of(slot(A, FRIDAY, "10:00")));

        assertThat(plan.toInsert()).isEmpty();
        assertThat(plan.toDelete()).containsExactly(slot(A, FRIDAY, "10:00"));
    }

    @Test
    void rejectsInvalidTimeFormat() {
        assertBadRequest(() -> plan(Set.of(target(A, FRIDAY)), Set.of(slot(A, FRIDAY, "10:15")), List.of()),
                "INVALID_RESERVATION_TIME");
        assertBadRequest(() -> plan(Set.of(target(A, FRIDAY)), Set.of(slot(A, FRIDAY, "24:00")), List.of()),
                "INVALID_RESERVATION_TIME");
    }

    @Test
    void rejectsDatesOutsideTheThreeWeekWindow() {
        LocalDate yesterday = TODAY.minusDays(1);
        LocalDate tooFar = TODAY.plusDays(22);

        assertBadRequest(() -> plan(Set.of(target(A, yesterday)), Set.of(slot(A, yesterday, "10:00")), List.of()),
                "RESERVATION_WINDOW_EXCEEDED");
        assertBadRequest(() -> plan(Set.of(target(A, tooFar)), Set.of(slot(A, tooFar, "10:00")), List.of()),
                "RESERVATION_WINDOW_EXCEEDED");
        LocalDate lastDay = TODAY.plusDays(21);
        assertThat(plan(Set.of(target(A, lastDay)), Set.of(slot(A, lastDay, "10:00")), List.of()).toInsert())
                .hasSize(1);
    }

    @Test
    void rejectsPastTimesTodayButKeepsExistingOnes() {
        assertBadRequest(() -> plan(Set.of(target(A, TODAY)), Set.of(slot(A, TODAY, "10:00")), List.of()),
                "PAST_RESERVATION_TIME");

        // 이미 있던 10:00을 그대로 두고 10:30을 추가하는 것은 허용한다
        Plan plan = plan(Set.of(target(A, TODAY)),
                Set.of(slot(A, TODAY, "10:00"), slot(A, TODAY, "10:30")),
                List.of(slot(A, TODAY, "10:00")));
        assertThat(plan.toInsert()).containsExactly(slot(A, TODAY, "10:30"));
    }

    @Test
    void weeklyLimitIsEightSlotsPerLectureMondayToSunday() {
        LocalDate monday = LocalDate.of(2026, 11, 30);
        LocalDate wednesday = LocalDate.of(2026, 12, 2);
        var existing = List.of(
                slot(A, monday, "09:00"), slot(A, monday, "09:30"), slot(A, monday, "13:00"), slot(A, monday, "13:30"),
                slot(A, monday, "17:00"), slot(A, monday, "17:30"), slot(A, monday, "20:00")
        );

        // 7칸 + 1칸 = 8칸은 가능
        assertThat(plan(Set.of(target(A, wednesday)), Set.of(slot(A, wednesday, "10:00")), existing).toInsert())
                .hasSize(1);
        // 7칸 + 2칸 = 9칸은 불가
        assertBadRequest(() -> plan(Set.of(target(A, wednesday)),
                Set.of(slot(A, wednesday, "10:00"), slot(A, wednesday, "15:00")), existing), "WEEKLY_LIMIT_EXCEEDED");
        // 다른 강의는 따로 센다
        assertThat(plan(Set.of(target(B, wednesday)),
                Set.of(slot(B, wednesday, "10:00"), slot(B, wednesday, "15:00")), existing).toInsert()).hasSize(2);
    }

    @Test
    void weeklyLimitDoesNotBlockReducingAnOverLimitWeek() {
        LocalDate monday = LocalDate.of(2026, 11, 30);
        LocalDate tuesday = LocalDate.of(2026, 12, 1);
        var existing = new java.util.ArrayList<Slot>();
        for (String time : List.of("09:00", "11:00", "13:00", "15:00", "17:00")) existing.add(slot(A, monday, time));
        for (String time : List.of("09:00", "11:00", "13:00", "15:00")) existing.add(slot(A, tuesday, time));

        Plan plan = plan(Set.of(target(A, tuesday)), Set.of(slot(A, tuesday, "09:00")), existing);

        assertThat(plan.toInsert()).isEmpty();
        assertThat(plan.toDelete()).hasSize(3);
    }

    @Test
    void continuousLimitCountsAllLecturesOnTheSameDay() {
        var existing = List.of(slot(B, FRIDAY, "10:00"), slot(B, FRIDAY, "10:30"));

        // B 10:00~11:00 + A 11:00~12:00 = 연속 4칸은 가능
        assertThat(plan(Set.of(target(A, FRIDAY)),
                Set.of(slot(A, FRIDAY, "11:00"), slot(A, FRIDAY, "11:30")), existing).toInsert()).hasSize(2);
        // 연속 5칸은 불가
        assertBadRequest(() -> plan(Set.of(target(A, FRIDAY)),
                        Set.of(slot(A, FRIDAY, "11:00"), slot(A, FRIDAY, "11:30"), slot(A, FRIDAY, "12:00")), existing),
                "CONTINUOUS_LIMIT_EXCEEDED");
        // 사이가 비면 다시 센다
        assertThat(plan(Set.of(target(A, FRIDAY)),
                Set.of(slot(A, FRIDAY, "11:30"), slot(A, FRIDAY, "12:00"), slot(A, FRIDAY, "12:30")), existing)
                .toInsert()).hasSize(3);
    }

    @Test
    void rejectsTheSameTimeInTwoLectures() {
        assertBadRequest(() -> plan(Set.of(target(A, FRIDAY)), Set.of(slot(A, FRIDAY, "10:00")),
                List.of(slot(B, FRIDAY, "10:00"))), "TIME_CONFLICT");
    }

    @Test
    void movingBetweenLecturesInOneCartIsAllowed() {
        Plan plan = plan(Set.of(target(A, FRIDAY), target(B, FRIDAY)),
                Set.of(slot(A, FRIDAY, "10:00")),
                List.of(slot(B, FRIDAY, "10:00")));

        assertThat(plan.toInsert()).containsExactly(slot(A, FRIDAY, "10:00"));
        assertThat(plan.toDelete()).containsExactly(slot(B, FRIDAY, "10:00"));
    }

    private static Plan plan(Set<Target> targets, Set<Slot> cart, List<Slot> existing) {
        return OnlineLectureReservationRules.plan(new LinkedHashSet<>(targets), new LinkedHashSet<>(cart), existing, NOW);
    }

    private static Slot slot(long lectureId, LocalDate date, String time) {
        return new Slot(lectureId, date, time);
    }

    private static Target target(long lectureId, LocalDate date) {
        return new Target(lectureId, date);
    }

    private static void assertBadRequest(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOf(BadRequestException.class).hasMessage(code);
    }
}
