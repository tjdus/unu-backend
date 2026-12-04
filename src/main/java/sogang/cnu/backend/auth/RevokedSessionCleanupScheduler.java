package sogang.cnu.backend.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class RevokedSessionCleanupScheduler {

    private final RevokedSessionRepository revokedSessionRepository;

    @Scheduled(cron = "0 40 4 * * *", zone = "Asia/Seoul")
    @Transactional
    public void deleteExpired() {
        int deleted = revokedSessionRepository.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Deleted {} expired revoked sessions", deleted);
        }
    }
}
