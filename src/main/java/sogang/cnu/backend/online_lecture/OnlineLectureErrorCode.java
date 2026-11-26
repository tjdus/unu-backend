package sogang.cnu.backend.online_lecture;

/**
 * 프론트엔드(lib/online-lecture/api.ts)가 응답 본문에서 찾아 사용자 문구로 바꾸는 코드.
 * Supabase RPC 시절의 코드 이름을 그대로 쓴다.
 */
final class OnlineLectureErrorCode {
    /** 인강 활동 참여가 승인되지 않았거나 예약할 수 있는 강의가 하나도 없음 */
    static final String NO_ENROLLMENT = "NO_ENROLLMENT";
    /** 그 강의는 예약 권한이 없음 */
    static final String NOT_ENROLLED = "NOT_ENROLLED";
    static final String INVALID_CART_ITEM = "INVALID_CART_ITEM";
    static final String INVALID_DATE = "INVALID_DATE";
    static final String INVALID_RESERVATION_TIME = "INVALID_RESERVATION_TIME";
    static final String RESERVATION_WINDOW_EXCEEDED = "RESERVATION_WINDOW_EXCEEDED";
    static final String PAST_RESERVATION_TIME = "PAST_RESERVATION_TIME";
    static final String WEEKLY_LIMIT_EXCEEDED = "WEEKLY_LIMIT_EXCEEDED";
    static final String CONTINUOUS_LIMIT_EXCEEDED = "CONTINUOUS_LIMIT_EXCEEDED";
    static final String TIME_CONFLICT = "TIME_CONFLICT";
    static final String ALREADY_RESERVED = "ALREADY_RESERVED";

    private OnlineLectureErrorCode() {
    }
}
