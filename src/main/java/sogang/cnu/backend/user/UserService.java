package sogang.cnu.backend.user;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sogang.cnu.backend.activity_participant.ActivityParticipant;
import sogang.cnu.backend.activity_participant.ActivityParticipantRepository;
import sogang.cnu.backend.activity_participant.ActivityParticipantStatus;
import sogang.cnu.backend.common.exception.BadRequestException;
import sogang.cnu.backend.common.exception.NotFoundException;
import sogang.cnu.backend.quarter.CurrentQuarter;
import sogang.cnu.backend.quarter.CurrentQuarterRepository;
import sogang.cnu.backend.quarter.Quarter;
import sogang.cnu.backend.quarter.QuarterRepository;
import sogang.cnu.backend.role.Role;
import sogang.cnu.backend.role.RoleRepository;
import sogang.cnu.backend.user.dto.UserResponseDto;
import sogang.cnu.backend.user.dto.UserRoleUpdateRequestDto;
import sogang.cnu.backend.user.dto.UserSummaryResponseDto;
import sogang.cnu.backend.user_role.UserRole;

import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final UserRepositoryCustom userRepositoryCustom;
    private final UserMapper userMapper;
    private final RoleRepository roleRepository;
    private final EntityManager entityManager;
    private final CurrentQuarterRepository currentQuarterRepository;
    private final ActivityParticipantRepository activityParticipantRepository;

    @Transactional(readOnly = true)
    public UserResponseDto getByStudentId(String studentId) {
        User user = userRepository.findByStudentId(studentId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return userMapper.toResponseDto(user);
    }

    @Transactional(readOnly = true)
    public UserResponseDto getById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return userMapper.toResponseDto(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponseDto> getAll() {
        return userRepository.findAll().stream()
                .filter(user -> user.getMemberStatus() != MemberStatus.REMOVED)
                .map(userMapper::toResponseDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserResponseDto> search(String role, Boolean isCurrentQuarterActive, String joinedQuarter, String name, String studentId) {
        List<User> users = userRepositoryCustom.search(role, isCurrentQuarterActive, joinedQuarter, name, studentId);
        return users.stream()
                .filter(user -> user.getMemberStatus() != MemberStatus.REMOVED)
                .map(userMapper::toResponseDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserSummaryResponseDto> searchSummaries(String name, String studentId) {
        if ((name == null || name.isBlank()) && (studentId == null || studentId.isBlank())) {
            return List.of();
        }

        return userRepositoryCustom.search(null, null, null, name, studentId).stream()
                .filter(user -> user.getMemberStatus() != MemberStatus.REMOVED)
                .limit(20)
                .map(user -> UserSummaryResponseDto.builder()
                        .id(user.getId())
                        .name(user.getName())
                        .studentId(user.getStudentId())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserSummaryResponseDto> searchActiveSummaries(String query) {
        if (query == null || query.trim().length() < 2) {
            return List.of();
        }

        String normalized = query.trim();
        boolean studentIdQuery = normalized.chars().allMatch(Character::isDigit);
        return userRepositoryCustom.search(
                        null,
                        null,
                        null,
                        studentIdQuery ? null : normalized,
                        studentIdQuery ? normalized : null
                ).stream()
                .filter(user -> user.getMemberStatus() == MemberStatus.MEMBER)
                .limit(10)
                .map(user -> UserSummaryResponseDto.builder()
                        .id(user.getId())
                        .name(user.getName())
                        .studentId(user.getStudentId())
                        .build())
                .toList();
    }

    @Transactional
    public UserResponseDto changeUserRole(UserRoleUpdateRequestDto request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new NotFoundException("User not found"));

        List<Role> newRoles = request.getRoles().stream()
                .map(roleName -> roleRepository.findByName(roleName)
                        .orElseThrow(() -> new NotFoundException("Role not found: " + roleName)))
                .toList();

        user.getUserRoles().clear();
        entityManager.flush();

        List<UserRole> userRoles = newRoles.stream()
                .map(role -> UserRole.builder().user(user).role(role).build())
                .collect(Collectors.toList());
        user.getUserRoles().addAll(userRoles);
        // 토큰에 담긴 권한이 바로 바뀌도록 기존 로그인을 모두 끊는다(다시 로그인하면 새 권한이 담긴다).
        user.invalidateSessions();
        // flush 해야 UserRole의 생성 id가 발급된다. 없으면 응답의 userRoles[].id가 전부 null이다.
        entityManager.flush();

        return userMapper.toResponseDto(user);
    }

    @Transactional
    public void removeUsers(UUID currentUserId, List<UUID> userIds) {
        Set<UUID> uniqueIds = new LinkedHashSet<>(userIds);
        if (uniqueIds.contains(currentUserId)) {
            throw new BadRequestException("현재 로그인한 계정은 삭제할 수 없습니다.");
        }

        List<User> users = userRepository.findAllById(uniqueIds);
        if (users.size() != uniqueIds.size()) {
            throw new NotFoundException("삭제할 학회원을 찾을 수 없습니다.");
        }
        users.forEach(User::markRemoved);
    }

    private UUID FIXED_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private CurrentQuarter getOne() {
        return currentQuarterRepository.findById(FIXED_ID)
                .orElseGet(() -> {
                    CurrentQuarter cq = new CurrentQuarter(FIXED_ID, null);
                    return currentQuarterRepository.save(cq);
                });
    }


    @Transactional
    public void calculateAndUpdateCurrentQuarterActive() {
        Quarter currentQuarter = getOne().getQuarter();

        List<ActivityParticipant> participants = activityParticipantRepository
                .findByActivityQuarterId(currentQuarter.getId());

        Set<UUID> activeUserIds = participants.stream()
                .filter(ap -> ap.getStatus() == ActivityParticipantStatus.APPROVED)
                .map(ap -> ap.getUser().getId())
                .collect(Collectors.toSet());

        List<User> allUsers = userRepository.findAll();
        for (User user : allUsers) {
            if (user.getMemberStatus() == MemberStatus.REMOVED) continue;
            user.updateActiveStatus(activeUserIds.contains(user.getId()));
        }
    }

    @Transactional
    public UserResponseDto updateUserActiveStatus(UUID id, boolean isCurrentQuarterActive) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));
        if (user.getMemberStatus() == MemberStatus.REMOVED) {
            throw new BadRequestException("삭제된 학회원의 활동 상태는 변경할 수 없습니다.");
        }
        user.updateActiveStatus(isCurrentQuarterActive);
        return userMapper.toResponseDto(user);
    }

}
