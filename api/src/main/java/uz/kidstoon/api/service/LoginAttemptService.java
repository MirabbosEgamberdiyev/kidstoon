package uz.kidstoon.api.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.StaffUserRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Persists failed login attempt counters and account lockouts in a separate transaction
 * so authentication failure exceptions do not roll back brute-force lockout state.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final long LOCKOUT_MINUTES = 15;

    private final UserAccountRepository userRepository;
    private final StaffUserRepository staffUserRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedLogin(UUID userId) {
        UserAccount user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setLockedUntil(Instant.now().plus(LOCKOUT_MINUTES, ChronoUnit.MINUTES));
            log.warn("Account {} locked for {} minutes due to {} failed login attempts",
                    user.getId(), LOCKOUT_MINUTES, attempts);
        }
        userRepository.save(user);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedStaffLogin(UUID staffId) {
        StaffUser staff = staffUserRepository.findById(staffId).orElse(null);
        if (staff == null) {
            return;
        }
        int attempts = staff.getFailedLoginAttempts() + 1;
        staff.setFailedLoginAttempts(attempts);
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            staff.setLockedUntil(Instant.now().plus(LOCKOUT_MINUTES, ChronoUnit.MINUTES));
            log.warn("Staff account {} locked for {} minutes due to {} failed login attempts",
                    staff.getId(), LOCKOUT_MINUTES, attempts);
        }
        staffUserRepository.save(staff);
    }
}
