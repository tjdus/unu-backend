package sogang.cnu.backend.user;

import jakarta.persistence.*;
import lombok.*;
import sogang.cnu.backend.quarter.Quarter;
import sogang.cnu.backend.role.Role;
import sogang.cnu.backend.user.command.UserCreateCommand;
import sogang.cnu.backend.user.command.UserUpdateCommand;
import sogang.cnu.backend.user_role.UserRole;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String username;

    private String password;

    @Column(name = "student_id", nullable = false, unique = true)
    private String studentId;

    @Column(name = "github_id", unique = true)
    private String githubId;

    @Column(name = "phone_number", unique = true)
    private String phoneNumber;

    private String major;

    private String subMajor;

    @Column(unique = true)
    private String email;

    @Column(nullable = false, name="is_current_quarter_active")
    @Builder.Default
    private Boolean isCurrentQuarterActive = false;

    @ManyToOne
    @JoinColumn(name = "joined_quarter_id")
    private Quarter joinedQuarter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private MemberStatus memberStatus = MemberStatus.MEMBER;

    @Column(name = "is_alumni", nullable = false)
    @Builder.Default
    private Boolean isAlumni = false;

    @Builder.Default
    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserRole> userRoles = new ArrayList<>();

    /**
     * 발급된 토큰의 버전. 비밀번호 변경·초기화, 권한 변경, 탈퇴 처리 때 올려서
     * 그 전에 발급된 access/refresh 토큰을 모두 무효로 만든다.
     * 기존 행에 컬럼을 추가할 때 값이 채워지도록 DB 기본값을 둔다(ddl-auto=update).
     */
    @Column(name = "token_version", nullable = false, columnDefinition = "integer not null default 0")
    @Builder.Default
    private Integer tokenVersion = 0;

    public void update(UserUpdateCommand command) {
        this.name = command.getName();
        this.username = command.getUsername();
        this.studentId = command.getStudentId();
        this.githubId = command.getGithubId();
        this.phoneNumber = command.getPhoneNumber();
        this.email = command.getEmail();
    }

    public void updatePassword(String newPassword) {
        this.password = newPassword;
        invalidateSessions();
    }

    /** 이 회원에게 발급된 모든 토큰을 무효로 만든다. */
    public void invalidateSessions() {
        this.tokenVersion = currentTokenVersion() + 1;
    }

    public int currentTokenVersion() {
        return tokenVersion == null ? 0 : tokenVersion;
    }

    public void updateActiveStatus(Boolean isCurrentQuarterActive) {
        this.isCurrentQuarterActive = isCurrentQuarterActive;
    }

    public boolean activateForCurrentQuarter() {
        if (memberStatus == MemberStatus.REMOVED || Boolean.TRUE.equals(isCurrentQuarterActive)) {
            return false;
        }
        isCurrentQuarterActive = true;
        return true;
    }

    public void markRemoved() {
        this.memberStatus = MemberStatus.REMOVED;
        this.isCurrentQuarterActive = false;
        invalidateSessions();
    }

    public static User create(UserCreateCommand command) {
        return User.builder()
                .name(command.getName())
                .username(command.getUsername())
                .password(command.getPassword())
                .studentId(command.getStudentId())
                .major(command.getMajor())
                .subMajor(command.getSubMajor())
                .githubId(command.getGithubId())
                .phoneNumber(command.getPhoneNumber())
                .email(command.getEmail())
                .isCurrentQuarterActive(true)
                .joinedQuarter(command.getJoinedQuarter())
                .build();
    }
}
