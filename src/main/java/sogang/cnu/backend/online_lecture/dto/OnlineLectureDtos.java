package sogang.cnu.backend.online_lecture.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 인강 예약 API의 요청·응답 형식. 프론트엔드가 Supabase RPC 응답을 그대로 쓰던 구조라
 * 필드 이름(res_date, login_id 등)을 바꾸지 않는다.
 */
public final class OnlineLectureDtos {

    private OnlineLectureDtos() {
    }

    public record LectureResponse(
            Long id,
            String name,
            String category,
            String level,
            String description,
            boolean enrolled
    ) {
    }

    public record ReservationResponse(
            Long id,
            String lecture,
            @JsonProperty("res_date") LocalDate resDate,
            @JsonProperty("res_time") String resTime
    ) {
    }

    public record BootstrapResponse(
            List<LectureResponse> lectures,
            List<ReservationResponse> reservations
    ) {
    }

    public record AccountResponse(
            @JsonProperty("login_id") String loginId,
            @JsonProperty("login_password") String loginPassword,
            @JsonProperty("course_url") String courseUrl,
            String note
    ) {
    }

    public record AdminReservationResponse(
            Long id,
            @JsonProperty("res_date") LocalDate resDate,
            @JsonProperty("res_time") String resTime,
            String lecture,
            @JsonProperty("student_id") String studentId,
            @JsonProperty("user_name") String userName
    ) {
    }

    /** 프론트엔드가 함께 보내는 addTimes·removeTimes는 계산에 쓰지 않으므로 받지 않는다. */
    public record CartItem(
            @NotBlank(message = "INVALID_CART_ITEM") @Size(max = 200, message = "INVALID_CART_ITEM") String lecture,
            @NotBlank(message = "INVALID_CART_ITEM") String date,
            @NotNull(message = "INVALID_CART_ITEM") @Size(max = 48, message = "INVALID_CART_ITEM") List<String> times
    ) {
    }

    public record CartRequest(
            @NotEmpty(message = "INVALID_CART_ITEM") @Size(max = 50, message = "INVALID_CART_ITEM")
            List<@Valid @NotNull(message = "INVALID_CART_ITEM") CartItem> items
    ) {
    }

    public record CancelRequest(
            @NotEmpty(message = "INVALID_CART_ITEM") @Size(max = 200, message = "INVALID_CART_ITEM")
            List<@NotNull(message = "INVALID_CART_ITEM") @Positive(message = "INVALID_CART_ITEM") Long> ids
    ) {
    }
}
