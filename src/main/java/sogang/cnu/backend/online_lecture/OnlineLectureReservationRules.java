package sogang.cnu.backend.online_lecture;

import sogang.cnu.backend.common.exception.BadRequestException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static sogang.cnu.backend.online_lecture.OnlineLectureErrorCode.*;

/**
 * 인강 예약 규칙. DB 없이 계산만 하므로 단위 테스트로 검증한다.
 * Supabase의 save_reservation_cart 함수와 예약 트리거를 옮긴 것이다.
 */
final class OnlineLectureReservationRules {

    /** 강의별로 한 주(월~일)에 예약할 수 있는 칸 수 (30분 × 8 = 4시간) */
    static final int WEEKLY_LIMIT_SLOTS = 8;
    /** 하루에 모든 강의를 합쳐 연속으로 예약할 수 있는 칸 수 (30분 × 4 = 2시간) */
    static final int CONTINUOUS_LIMIT_SLOTS = 4;
    /** 오늘부터 며칠 뒤까지 예약할 수 있는지 */
    static final int WINDOW_DAYS = 21;

    private static final Pattern TIME = Pattern.compile("^([01]\\d|2[0-3]):(00|30)$");

    record Target(long lectureId, LocalDate date) {
    }

    record Slot(long lectureId, LocalDate date, String time) {
        Target target() {
            return new Target(lectureId, date);
        }
    }

    record Plan(Set<Slot> toInsert, Set<Slot> toDelete) {
    }

    private OnlineLectureReservationRules() {
    }

    static int minutes(String time) {
        if (time == null || !TIME.matcher(time).matches()) {
            throw new BadRequestException(INVALID_RESERVATION_TIME);
        }
        return Integer.parseInt(time.substring(0, 2)) * 60 + Integer.parseInt(time.substring(3));
    }

    static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /**
     * 장바구니를 저장했을 때 추가·삭제할 칸을 계산하고 규칙을 검사한다.
     *
     * @param targets     바꿀 (강의, 날짜). 이 조합의 내 예약은 cart 내용으로 통째로 바뀐다.
     * @param cart        저장 후 targets 안에 남아야 하는 칸 전체
     * @param existingOwn targets 날짜가 속한 주 전체의 내 예약 (모든 강의)
     * @param now         한국 시간 기준 현재 시각
     */
    static Plan plan(Set<Target> targets, Set<Slot> cart, Collection<Slot> existingOwn, LocalDateTime now) {
        for (Slot slot : cart) {
            minutes(slot.time());
            if (!targets.contains(slot.target())) {
                throw new BadRequestException(INVALID_CART_ITEM);
            }
        }

        Set<Slot> existing = new HashSet<>(existingOwn);
        Set<Slot> toInsert = cart.stream()
                .filter(slot -> !existing.contains(slot))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Slot> toDelete = existing.stream()
                .filter(slot -> targets.contains(slot.target()) && !cart.contains(slot))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // 기간과 지난 시간은 새로 잡는 칸만 검사한다. 이미 있던 칸을 그대로 두는 것은 막지 않는다.
        LocalDate today = now.toLocalDate();
        int nowMinutes = now.getHour() * 60 + now.getMinute();
        for (Slot slot : toInsert) {
            if (slot.date().isBefore(today) || slot.date().isAfter(today.plusDays(WINDOW_DAYS))) {
                throw new BadRequestException(RESERVATION_WINDOW_EXCEEDED);
            }
            if (slot.date().equals(today) && minutes(slot.time()) <= nowMinutes) {
                throw new BadRequestException(PAST_RESERVATION_TIME);
            }
        }

        // 저장 후의 내 예약: targets 밖에 있던 칸 + 장바구니
        List<Slot> after = Stream.concat(
                existing.stream().filter(slot -> !targets.contains(slot.target())),
                cart.stream()
        ).toList();

        checkWeeklyLimit(targets, toInsert, after);
        checkDailyRules(targets, toInsert, after);

        return new Plan(toInsert, toDelete);
    }

    /** 칸을 새로 추가하는 강의·주만 검사한다. 줄이기만 하는 저장은 막지 않는다. */
    private static void checkWeeklyLimit(Set<Target> targets, Set<Slot> toInsert, List<Slot> after) {
        Set<Target> lectureWeeks = targets.stream()
                .map(target -> new Target(target.lectureId(), weekStart(target.date())))
                .collect(Collectors.toSet());

        for (Target lectureWeek : lectureWeeks) {
            boolean adds = toInsert.stream().anyMatch(slot -> inLectureWeek(slot, lectureWeek));
            if (!adds) continue;

            long count = after.stream().filter(slot -> inLectureWeek(slot, lectureWeek)).count();
            if (count > WEEKLY_LIMIT_SLOTS) {
                throw new BadRequestException(WEEKLY_LIMIT_EXCEEDED);
            }
        }
    }

    private static boolean inLectureWeek(Slot slot, Target lectureWeek) {
        return slot.lectureId() == lectureWeek.lectureId() && weekStart(slot.date()).equals(lectureWeek.date());
    }

    /** 같은 시간 중복과 연속 한도는 강의를 가리지 않고 하루 단위로 본다. */
    private static void checkDailyRules(Set<Target> targets, Set<Slot> toInsert, List<Slot> after) {
        Set<LocalDate> dates = targets.stream().map(Target::date).collect(Collectors.toCollection(TreeSet::new));

        for (LocalDate date : dates) {
            List<Slot> added = toInsert.stream().filter(slot -> slot.date().equals(date)).toList();
            if (added.isEmpty()) continue;

            List<Slot> day = after.stream().filter(slot -> slot.date().equals(date)).toList();

            for (Slot slot : added) {
                boolean conflict = day.stream().anyMatch(other ->
                        other.time().equals(slot.time()) && other.lectureId() != slot.lectureId());
                if (conflict) {
                    throw new BadRequestException(TIME_CONFLICT);
                }
            }

            int[] times = day.stream().map(Slot::time).distinct()
                    .mapToInt(OnlineLectureReservationRules::minutes).sorted().toArray();
            if (longestRun(times) > CONTINUOUS_LIMIT_SLOTS) {
                throw new BadRequestException(CONTINUOUS_LIMIT_EXCEEDED);
            }
        }
    }

    private static int longestRun(int[] sortedMinutes) {
        if (sortedMinutes.length == 0) return 0;
        int run = 1;
        int max = 1;
        for (int i = 1; i < sortedMinutes.length; i++) {
            run = sortedMinutes[i] == sortedMinutes[i - 1] + 30 ? run + 1 : 1;
            max = Math.max(max, run);
        }
        return max;
    }
}
