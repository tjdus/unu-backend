package sogang.cnu.backend.online_lecture;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sogang.cnu.backend.activity.Activity;
import sogang.cnu.backend.activity_participant.ActivityParticipant;
import sogang.cnu.backend.activity_participant.ActivityParticipantRepository;
import sogang.cnu.backend.activity_participant.ActivityParticipantStatus;
import sogang.cnu.backend.common.exception.BadRequestException;
import sogang.cnu.backend.common.exception.ForbiddenException;
import sogang.cnu.backend.common.exception.NotFoundException;
import sogang.cnu.backend.common.exception.ReservationConflictException;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Plan;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Slot;
import sogang.cnu.backend.online_lecture.OnlineLectureReservationRules.Target;
import sogang.cnu.backend.online_lecture.dto.OnlineLectureDtos.*;
import sogang.cnu.backend.quarter.CurrentQuarterService;
import sogang.cnu.backend.user.User;
import sogang.cnu.backend.user.UserRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static sogang.cnu.backend.online_lecture.OnlineLectureErrorCode.*;

@Service
@RequiredArgsConstructor
public class OnlineLectureService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String LECTURE_ACTIVITY_TYPE = "LECTURE";

    private final OnlineLectureRepository lectureRepository;
    private final OnlineLectureAccountRepository accountRepository;
    private final OnlineLectureEnrollmentRepository enrollmentRepository;
    private final OnlineLectureReservationRepository reservationRepository;
    private final ActivityParticipantRepository participantRepository;
    private final CurrentQuarterService currentQuarterService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public BootstrapResponse bootstrap(UUID userId) {
        Set<Long> enrolled = requireAccess(userId);
        List<LectureResponse> lectures = lectureRepository.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(lecture -> new LectureResponse(
                        lecture.getId(),
                        lecture.getName(),
                        lecture.getCategory(),
                        lecture.getLevel(),
                        lecture.getDescription(),
                        enrolled.contains(lecture.getId())
                ))
                .toList();
        return new BootstrapResponse(lectures, findMyReservations(userId));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> getMyReservations(UUID userId) {
        requireAccess(userId);
        return findMyReservations(userId);
    }

    @Transactional(readOnly = true)
    public List<String> getReservedTimes(UUID userId, String lectureName, String date) {
        requireAccess(userId);
        LocalDate resDate = parseDate(date);
        return lectureRepository.findByName(lectureName)
                .map(lecture -> reservationRepository.findReservedTimes(lecture.getId(), resDate))
                .orElse(List.of());
    }

    /** 그날 그 강의를 예약한 회원에게만 수강 계정을 보여준다. */
    @Transactional(readOnly = true)
    public Optional<AccountResponse> getAccount(UUID userId, String lectureName, String date) {
        requireAccess(userId);
        LocalDate resDate = parseDate(date);
        return lectureRepository.findByName(lectureName)
                .filter(lecture -> reservationRepository.existsByUser_IdAndLecture_IdAndResDate(
                        userId, lecture.getId(), resDate))
                .flatMap(lecture -> accountRepository.findByLecture_IdAndActiveTrueOrderByIdAsc(lecture.getId())
                        .stream().findFirst())
                .map(account -> new AccountResponse(
                        account.getLoginId(),
                        account.getLoginPassword(),
                        blankToNull(account.getCourseUrl()),
                        account.getNote()
                ));
    }

    /**
     * 장바구니에 담긴 (강의, 날짜)마다 내 예약을 장바구니 내용으로 통째로 바꾼다.
     * 같은 회원의 요청은 회원 행 잠금으로 하나씩 처리하고, 다른 회원과의 충돌은 유니크 제약으로 막는다.
     */
    @Transactional
    public void saveCart(UUID userId, List<CartItem> items) {
        Set<Long> enrolled = requireAccess(userId);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        Set<String> names = items.stream().map(item -> item.lecture().trim()).collect(Collectors.toSet());
        Map<String, OnlineLecture> lecturesByName = lectureRepository.findByNameIn(names).stream()
                .collect(Collectors.toMap(OnlineLecture::getName, Function.identity()));

        Map<Long, OnlineLecture> lecturesById = new HashMap<>();
        Set<Target> targets = new LinkedHashSet<>();
        Set<Slot> cart = new LinkedHashSet<>();
        for (CartItem item : items) {
            OnlineLecture lecture = lecturesByName.get(item.lecture().trim());
            if (lecture == null || !lecture.isActive() || !enrolled.contains(lecture.getId())) {
                throw new ForbiddenException(NOT_ENROLLED);
            }
            lecturesById.put(lecture.getId(), lecture);

            LocalDate date = parseDate(item.date());
            targets.add(new Target(lecture.getId(), date));
            for (String time : item.times()) {
                OnlineLectureReservationRules.minutes(time);
                cart.add(new Slot(lecture.getId(), date, time));
            }
        }

        LocalDate from = targets.stream().map(t -> OnlineLectureReservationRules.weekStart(t.date()))
                .min(Comparator.naturalOrder()).orElseThrow();
        LocalDate to = targets.stream().map(t -> OnlineLectureReservationRules.weekStart(t.date()).plusDays(6))
                .max(Comparator.naturalOrder()).orElseThrow();
        Map<Slot, OnlineLectureReservation> ownBySlot = reservationRepository.findByUserIdBetween(userId, from, to)
                .stream()
                .collect(Collectors.toMap(OnlineLectureService::slotOf, Function.identity(), (a, b) -> a));

        Plan plan = OnlineLectureReservationRules.plan(targets, cart, ownBySlot.keySet(), now());

        if (!plan.toInsert().isEmpty()) {
            Set<Long> lectureIds = plan.toInsert().stream().map(Slot::lectureId).collect(Collectors.toSet());
            Set<LocalDate> dates = plan.toInsert().stream().map(Slot::date).collect(Collectors.toSet());
            boolean taken = reservationRepository.findByLectureIdsAndDates(lectureIds, dates).stream()
                    .anyMatch(r -> !r.getUser().getId().equals(userId) && plan.toInsert().contains(slotOf(r)));
            if (taken) {
                throw new ReservationConflictException(ALREADY_RESERVED);
            }
        }

        if (!plan.toDelete().isEmpty()) {
            reservationRepository.deleteAllInBatch(plan.toDelete().stream().map(ownBySlot::get).toList());
        }

        if (!plan.toInsert().isEmpty()) {
            List<OnlineLectureReservation> rows = plan.toInsert().stream()
                    .map(slot -> OnlineLectureReservation.builder()
                            .user(user)
                            .lecture(lecturesById.get(slot.lectureId()))
                            .resDate(slot.date())
                            .resTime(slot.time())
                            .build())
                    .toList();
            try {
                reservationRepository.saveAllAndFlush(rows);
            } catch (DataIntegrityViolationException e) {
                // 확인과 저장 사이에 다른 회원이 같은 칸을 먼저 잡은 경우
                throw new ReservationConflictException(ALREADY_RESERVED);
            }
        }
    }

    /** 내 예약만 지운다. 지워진 개수를 돌려준다. */
    @Transactional
    public int cancel(UUID userId, List<Long> ids) {
        requireAccess(userId);
        return reservationRepository.deleteOwned(userId, ids);
    }

    @Transactional(readOnly = true)
    public List<AdminReservationResponse> getReservationsOn(String date) {
        return reservationRepository.findAllOnDateForAdmin(parseDate(date)).stream()
                .map(OnlineLectureService::toAdminResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminReservationResponse> getUpcomingReservations() {
        return reservationRepository.findAllFromForAdmin(now().toLocalDate()).stream()
                .map(OnlineLectureService::toAdminResponse)
                .toList();
    }

    /**
     * 현재 분기 인강 활동 참여가 승인됐고, 예약할 수 있는 강의가 하나 이상 있어야 한다.
     * 예약할 수 있는 강의 ID를 돌려준다.
     */
    private Set<Long> requireAccess(UUID userId) {
        UUID currentQuarterId = currentQuarterService.getCurrentQuarterId();
        boolean approved = currentQuarterId != null && participantRepository.findByUserId(userId).stream()
                .anyMatch(participant -> isApprovedLectureParticipant(participant, currentQuarterId));
        if (!approved) {
            throw new ForbiddenException(NO_ENROLLMENT);
        }

        Set<Long> lectureIds = new HashSet<>(enrollmentRepository.findActiveLectureIdsByUserId(userId));
        if (lectureIds.isEmpty()) {
            throw new ForbiddenException(NO_ENROLLMENT);
        }
        return lectureIds;
    }

    private static boolean isApprovedLectureParticipant(ActivityParticipant participant, UUID quarterId) {
        if (participant.getStatus() != ActivityParticipantStatus.APPROVED) return false;
        Activity activity = participant.getActivity();
        return activity != null
                && activity.getActivityType() != null
                && LECTURE_ACTIVITY_TYPE.equals(activity.getActivityType().getCode())
                && activity.getQuarter() != null
                && quarterId.equals(activity.getQuarter().getId());
    }

    private List<ReservationResponse> findMyReservations(UUID userId) {
        return reservationRepository.findAllByUserIdWithLecture(userId).stream()
                .map(r -> new ReservationResponse(r.getId(), r.getLecture().getName(), r.getResDate(), r.getResTime()))
                .toList();
    }

    private static AdminReservationResponse toAdminResponse(OnlineLectureReservation r) {
        return new AdminReservationResponse(
                r.getId(),
                r.getResDate(),
                r.getResTime(),
                r.getLecture().getName(),
                r.getUser().getStudentId(),
                r.getUser().getName()
        );
    }

    private static Slot slotOf(OnlineLectureReservation r) {
        return new Slot(r.getLecture().getId(), r.getResDate(), r.getResTime());
    }

    private static LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BadRequestException(INVALID_DATE);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    LocalDateTime now() {
        return LocalDateTime.now(SEOUL);
    }
}
