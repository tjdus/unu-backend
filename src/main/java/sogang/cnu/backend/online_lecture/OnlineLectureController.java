package sogang.cnu.backend.online_lecture;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sogang.cnu.backend.online_lecture.dto.OnlineLectureDtos.*;
import sogang.cnu.backend.security.CurrentUser;
import sogang.cnu.backend.security.CustomUserDetails;

import java.util.List;

/** 인강 예약. 로그인한 회원 본인 기준으로만 동작한다. */
@RestController
@RequestMapping("/api/online-lectures")
@RequiredArgsConstructor
public class OnlineLectureController {

    private final OnlineLectureService onlineLectureService;

    @GetMapping("/bootstrap")
    public ResponseEntity<BootstrapResponse> bootstrap(@CurrentUser CustomUserDetails currentUser) {
        return ResponseEntity.ok(onlineLectureService.bootstrap(currentUser.getId()));
    }

    @GetMapping("/reservations/me")
    public ResponseEntity<List<ReservationResponse>> getMyReservations(@CurrentUser CustomUserDetails currentUser) {
        return ResponseEntity.ok(onlineLectureService.getMyReservations(currentUser.getId()));
    }

    /** 특정 강의·날짜에 이미 찬 시간. 누가 예약했는지는 보여주지 않는다. */
    @GetMapping("/reserved-slots")
    public ResponseEntity<List<String>> getReservedSlots(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam String lecture,
            @RequestParam String date
    ) {
        return ResponseEntity.ok(onlineLectureService.getReservedTimes(currentUser.getId(), lecture, date));
    }

    /** 계정이 없거나 그날 예약하지 않았으면 204 */
    @GetMapping("/account")
    public ResponseEntity<AccountResponse> getAccount(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam String lecture,
            @RequestParam String date
    ) {
        return onlineLectureService.getAccount(currentUser.getId(), lecture, date)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/reservations/cart")
    public ResponseEntity<Void> saveCart(
            @CurrentUser CustomUserDetails currentUser,
            @Valid @RequestBody CartRequest request
    ) {
        onlineLectureService.saveCart(currentUser.getId(), request.items());
        return ResponseEntity.noContent().build();
    }

    /** 지워진 개수를 돌려준다. 0이면 아무것도 지워지지 않은 것. */
    @PostMapping("/reservations/cancel")
    public ResponseEntity<Integer> cancel(
            @CurrentUser CustomUserDetails currentUser,
            @Valid @RequestBody CancelRequest request
    ) {
        return ResponseEntity.ok(onlineLectureService.cancel(currentUser.getId(), request.ids()));
    }

    @GetMapping("/admin/reservations")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<List<AdminReservationResponse>> getReservationsOn(@RequestParam String date) {
        return ResponseEntity.ok(onlineLectureService.getReservationsOn(date));
    }

    /** 오늘 이후의 모든 예약 */
    @GetMapping("/admin/reservations/summary")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<List<AdminReservationResponse>> getUpcomingReservations() {
        return ResponseEntity.ok(onlineLectureService.getUpcomingReservations());
    }
}
