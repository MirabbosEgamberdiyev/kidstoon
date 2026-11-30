package uz.kidstoon.api.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.MfaAttemptService;
import uz.kidstoon.api.security.RefreshTokenService;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.security.EnvelopeEncryptionService;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.Membership;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.UserAuthToken;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserAccountRepository userRepository;
    private final TenantRepository tenantRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final TotpService totpService;
    private final LoginAttemptService loginAttemptService;
    private final EnvelopeEncryptionService encryptionService;
    private final MfaAttemptService mfaAttemptService;
    private final AccountTokenService accountTokenService;
    private final AccountMailService accountMailService;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private volatile String dummyPasswordHash;

    @Transactional
    public LoginResponse signUp(SignUpRequest request, String ip, String userAgent) {
        if (!request.isAgeConfirmed18Plus()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Creators must be at least 18 years of age. Kids are viewers and may not create accounts.");
        }

        if (!request.isTermsAccepted()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Terms of Service must be accepted to create an account.");
        }

        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new KidsToonException(ErrorCode.CONFLICT, "Unable to create account with the provided details");
        }

        // 1. Create personal tenant
        String tenantName = request.getTenantName() != null && !request.getTenantName().isBlank()
                ? request.getTenantName().trim()
                : request.getDisplayName().trim() + "'s Studio";

        Tenant tenant = Tenant.builder()
                .name(tenantName)
                .type(TenantType.PERSONAL)
                .planId("free")
                .status(TenantStatus.ACTIVE)
                .country("UZ")
                .build();
        tenant = tenantRepository.save(tenant);

        // 2. Create UserAccount with Argon2id password hash
        UserAccount user = UserAccount.builder()
                .email(request.getEmail().trim().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .displayName(request.getDisplayName().trim())
                .emailVerified(false)
                .status(UserAccountStatus.ACTIVE)
                .marketingConsent(request.isMarketingConsent())
                .ageConfirmed18Plus(request.isAgeConfirmed18Plus())
                .termsAcceptedVersion("1.0")
                .termsAcceptedAt(Instant.now())
                .locale("uz")
                .timezone("Asia/Tashkent")
                .build();
        user = userRepository.save(user);

        // 3. Link as OWNER
        Membership membership = Membership.builder()
                .tenant(tenant)
                .user(user)
                .role(TenantRole.OWNER)
                .build();
        membershipRepository.save(membership);

        // 3b. Ask the creator to confirm their email address (best-effort, async delivery)
        sendVerificationIfNeeded(user);

        // 4. Issue credentials
        String accessToken = tokenProvider.generateToken(user, tenant.getId(), TenantRole.OWNER);
        String refreshToken = refreshTokenService.createRefreshToken(user, tenant, ip, userAgent);

        TenantDto activeTenantDto = toTenantDto(tenant, TenantRole.OWNER);
        return LoginResponse.builder()
                .token(accessToken)
                .refreshToken(refreshToken)
                .user(toUserDto(user))
                .activeTenant(activeTenantDto)
                .availableTenants(List.of(activeTenantDto))
                .build();
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String ip, String userAgent) {
        Optional<UserAccount> userOpt = userRepository.findByEmailIgnoreCase(request.getEmail());
        if (userOpt.isEmpty()) {
            // Perform dummy Argon2id verification to equalize response timing against account enumeration
            passwordEncoder.matches(request.getPassword(), getOrCreateDummyHash());
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }
        UserAccount user = userOpt.get();

        // Check account lock
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Account is temporarily locked due to multiple failed attempts. Try again later.");
        }

        // Verify password; failed attempts persist in REQUIRES_NEW so exception rollback cannot wipe lockout counter
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            loginAttemptService.recordFailedLogin(user.getId());
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        if (user.getStatus() != UserAccountStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Account is not active");
        }

        // Transparently upgrade legacy password hashes to current OWASP Argon2id parameters
        if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }

        // Reset failed attempts
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        // If MFA is enabled, issue short-lived MFA ticket
        if (user.isMfaEnabled()) {
            String mfaToken = generateMfaToken(user.getId());
            return LoginResponse.builder()
                    .mfaRequired(true)
                    .mfaToken(mfaToken)
                    .build();
        }

        return issueSessionForActiveMembership(user, ip, userAgent);
    }

    @Transactional
    public LoginResponse verifyMfa(MfaVerifyRequest request, String ip, String userAgent) {
        var claims = tokenProvider.parseAndVerifyType(request.getMfaToken(), JwtTokenProvider.TYP_MFA);
        if (!"USER".equals(claims.get("realm", String.class))) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid MFA token realm");
        }
        String jti = claims.getId();
        UUID userId = UUID.fromString(claims.getSubject());
        Instant ticketExp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : Instant.now().plusSeconds(300);

        mfaAttemptService.ensureTicketUsable(jti, ticketExp);

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        if (user.getStatus() != UserAccountStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Account is not active");
        }
        if (!user.isMfaEnabled() || user.getMfaSecret() == null || user.getMfaSecret().isBlank()) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "MFA is not properly configured for this account");
        }

        boolean verified = false;
        if (request.getCode() != null && !request.getCode().isBlank()) {
            String rawSecret = encryptionService.decrypt(user.getMfaSecret());
            var step = totpService.verifyCodeAndGetStep(rawSecret, request.getCode(), user.getMfaLastUsedStep());
            if (step.isPresent()) {
                user.setMfaLastUsedStep(step.getAsLong());
                userRepository.save(user);
                verified = true;
            }
        } else if (request.getRecoveryCode() != null && !request.getRecoveryCode().isBlank()) {
            String normalizedCode = request.getRecoveryCode().trim().toUpperCase();
            List<String> hashedCodes = new ArrayList<>(user.getRecoveryCodes());
            for (int i = 0; i < hashedCodes.size(); i++) {
                if (passwordEncoder.matches(normalizedCode, hashedCodes.get(i))) {
                    hashedCodes.remove(i);
                    user.setRecoveryCodes(hashedCodes);
                    userRepository.save(user);
                    verified = true;
                    log.info("User {} used a recovery code. Remaining codes: {}", user.getId(), hashedCodes.size());
                    break;
                }
            }
        }

        if (!verified) {
            mfaAttemptService.recordFailedAttempt(jti, userId, "USER", ticketExp);
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid 2FA code or recovery code");
        }

        mfaAttemptService.consumeTicket(jti, userId, "USER", ticketExp);
        return issueSessionForActiveMembership(user, ip, userAgent);
    }

    @Transactional
    public LoginResponse refreshToken(RefreshTokenRequest request, String ip, String userAgent) {
        var result = refreshTokenService.rotateRefreshToken(request.getRefreshToken(), ip, userAgent);

        if (result.user().getStatus() != UserAccountStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "User account is not active");
        }
        if (result.tenant().getStatus() != TenantStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Tenant account is not active");
        }

        Membership membership = membershipRepository.findByTenantIdAndUserId(result.tenant().getId(), result.user().getId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.ACCESS_DENIED, "Tenant membership no longer exists"));

        String newAccessToken = tokenProvider.generateToken(result.user(), result.tenant().getId(), membership.getRole());

        List<TenantDto> availableTenants = membershipRepository.findByUserId(result.user().getId()).stream()
                .filter(m -> m.getTenant().getStatus() == TenantStatus.ACTIVE)
                .map(m -> toTenantDto(m.getTenant(), m.getRole()))
                .toList();

        return LoginResponse.builder()
                .token(newAccessToken)
                .refreshToken(result.newRawRefreshToken())
                .user(toUserDto(result.user()))
                .activeTenant(toTenantDto(result.tenant(), membership.getRole()))
                .availableTenants(availableTenants)
                .build();
    }

    private LoginResponse issueSessionForActiveMembership(UserAccount user, String ip, String userAgent) {
        List<Membership> activeMemberships = membershipRepository.findByUserId(user.getId()).stream()
                .filter(m -> m.getTenant().getStatus() == TenantStatus.ACTIVE)
                .toList();
        if (activeMemberships.isEmpty()) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "User does not have an active tenant membership");
        }

        Membership active = activeMemberships.get(0);
        String accessToken = tokenProvider.generateToken(user, active.getTenant().getId(), active.getRole());
        String refreshToken = refreshTokenService.createRefreshToken(user, active.getTenant(), ip, userAgent);

        List<TenantDto> availableTenants = activeMemberships.stream()
                .map(m -> toTenantDto(m.getTenant(), m.getRole()))
                .toList();

        return LoginResponse.builder()
                .token(accessToken)
                .refreshToken(refreshToken)
                .user(toUserDto(user))
                .activeTenant(toTenantDto(active.getTenant(), active.getRole()))
                .availableTenants(availableTenants)
                .build();
    }

    private String getOrCreateDummyHash() {
        String hash = this.dummyPasswordHash;
        if (hash == null) {
            hash = passwordEncoder.encode("dummy-constant-time-check-password");
            this.dummyPasswordHash = hash;
        }
        return hash;
    }

    @Transactional
    public MfaSetupResponse setupMfa(UUID userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        String secret = totpService.generateSecret();
        String qrUri = totpService.getQrCodeUri(secret, user.getEmail());
        List<String> rawRecoveryCodes = totpService.generateRecoveryCodes();
        List<String> hashedRecoveryCodes = rawRecoveryCodes.stream()
                .map(code -> passwordEncoder.encode(code.trim().toUpperCase()))
                .toList();

        user.setPendingMfaSecret(encryptionService.encrypt(secret));
        user.setPendingRecoveryCodes(new ArrayList<>(hashedRecoveryCodes));
        userRepository.save(user);

        return MfaSetupResponse.builder()
                .secret(secret)
                .qrCodeUri(qrUri)
                .recoveryCodes(rawRecoveryCodes)
                .build();
    }

    @Transactional
    public void enableMfa(UUID userId, MfaEnableRequest request) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        if (user.getPendingMfaSecret() == null || user.getPendingMfaSecret().isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "MFA setup has not been initiated");
        }

        String rawPendingSecret = encryptionService.decrypt(user.getPendingMfaSecret());
        var step = totpService.verifyCodeAndGetStep(rawPendingSecret, request.getCode(), null);
        if (step.isEmpty()) {
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Verification code is incorrect");
        }

        user.setMfaSecret(user.getPendingMfaSecret());
        user.setRecoveryCodes(new ArrayList<>(user.getPendingRecoveryCodes()));
        user.setMfaLastUsedStep(step.getAsLong());
        user.setMfaEnabled(true);
        user.setPendingMfaSecret(null);
        user.setPendingRecoveryCodes(new ArrayList<>());
        userRepository.save(user);
    }

    // ---------------------------------------------------------------------------------------------
    // Password reset & email verification (single-use hashed tokens; see AccountTokenService)
    // ---------------------------------------------------------------------------------------------

    /**
     * Always completes silently, whether or not the email belongs to an account (anti-enumeration);
     * the controller returns an identical response in every case.
     */
    @Transactional
    public void forgotPassword(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        Optional<UserAccount> userOpt = userRepository.findByEmailIgnoreCase(email.trim());
        if (userOpt.isEmpty()) {
            return;
        }
        UserAccount user = userOpt.get();
        if (user.getStatus() != UserAccountStatus.ACTIVE
                || accountTokenService.isInCooldown(user, UserAuthToken.Purpose.PASSWORD_RESET)) {
            return;
        }
        String raw = accountTokenService.issue(user, UserAuthToken.Purpose.PASSWORD_RESET);
        accountMailService.sendPasswordReset(user, raw);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String newPassword = request.getNewPassword();
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw KidsToonException.localized(ErrorCode.VALIDATION_FAILED, "validation.password.size", MIN_PASSWORD_LENGTH);
        }
        UserAccount user = accountTokenService.redeem(request.getToken(), UserAuthToken.Purpose.PASSWORD_RESET)
                .orElseThrow(() -> KidsToonException.localized(ErrorCode.VALIDATION_FAILED, "error.auth.tokenInvalid"));
        if (user.getStatus() != UserAccountStatus.ACTIVE) {
            throw KidsToonException.localized(ErrorCode.VALIDATION_FAILED, "error.auth.tokenInvalid");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        refreshTokenService.revokeAllUserSessions(user.getId());
        log.info("Password reset completed for user {}", user.getId());
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        UserAccount user = accountTokenService.redeem(rawToken, UserAuthToken.Purpose.EMAIL_VERIFICATION)
                .orElseThrow(() -> KidsToonException.localized(ErrorCode.VALIDATION_FAILED, "error.auth.tokenInvalid"));
        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
            userRepository.save(user);
        }
    }

    /** No-op when the email is already verified or a token was just sent; never reveals either state. */
    @Transactional
    public void resendVerification(UUID userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        sendVerificationIfNeeded(user);
    }

    private void sendVerificationIfNeeded(UserAccount user) {
        if (user.isEmailVerified() || accountTokenService.isInCooldown(user, UserAuthToken.Purpose.EMAIL_VERIFICATION)) {
            return;
        }
        String raw = accountTokenService.issue(user, UserAuthToken.Purpose.EMAIL_VERIFICATION);
        accountMailService.sendEmailVerification(user, raw);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeToken(rawRefreshToken);
    }

    @Transactional
    public void logoutAll(UUID userId) {
        refreshTokenService.revokeAllUserSessions(userId);
    }

    @Transactional(readOnly = true)
    public LoginResponse getCurrentUserProfile(UUID userId, UUID tenantId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        List<Membership> memberships = membershipRepository.findByUserId(userId);
        Membership activeMembership = memberships.stream()
                .filter(m -> tenantId != null && m.getTenant().getId().equals(tenantId))
                .findFirst()
                .orElse(memberships.isEmpty() ? null : memberships.get(0));

        TenantDto activeDto = activeMembership != null
                ? toTenantDto(activeMembership.getTenant(), activeMembership.getRole())
                : null;

        List<TenantDto> availableDtos = memberships.stream()
                .map(m -> toTenantDto(m.getTenant(), m.getRole()))
                .toList();

        return LoginResponse.builder()
                .user(toUserDto(user))
                .activeTenant(activeDto)
                .availableTenants(availableDtos)
                .build();
    }

    private String generateMfaToken(UUID userId) {
        return tokenProvider.generateMfaToken(userId, "USER", UUID.randomUUID().toString());
    }

    private UUID parseMfaToken(String mfaToken) {
        var claims = tokenProvider.parseAndVerifyType(mfaToken, JwtTokenProvider.TYP_MFA);
        if (!"USER".equals(claims.get("realm", String.class))) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid MFA token realm");
        }
        return UUID.fromString(claims.getSubject());
    }

    public static UserDto toUserDto(UserAccount user) {
        return UserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .locale(user.getLocale())
                .timezone(user.getTimezone())
                .emailVerified(user.isEmailVerified())
                .mfaEnabled(user.isMfaEnabled())
                .active(user.getStatus() == UserAccountStatus.ACTIVE)
                .build();
    }

    public static TenantDto toTenantDto(Tenant tenant, TenantRole role) {
        return TenantDto.builder()
                .id(tenant.getId())
                .name(tenant.getName())
                .type(tenant.getType())
                .planId(tenant.getPlanId())
                .role(role)
                .build();
    }
}
