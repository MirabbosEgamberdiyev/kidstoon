package uz.kidstoon.api.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.RefreshTokenService;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.Membership;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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

    @Value("${kidstoon.jwt.secret:KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!}")
    private String jwtSecret;

    @Transactional
    public LoginResponse signUp(SignUpRequest request, String ip, String userAgent) {
        if (!request.isAgeConfirmed18Plus()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Creators must be at least 18 years of age. Kids are viewers and may not create accounts.");
        }

        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new KidsToonException(ErrorCode.CONFLICT, "An account with email " + request.getEmail() + " already exists");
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
        UserAccount user = userRepository.findByEmailIgnoreCase(request.getEmail())
                .orElseThrow(() -> new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password"));

        // Check account lock
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Account is temporarily locked due to multiple failed attempts. Try again later.");
        }

        // Verify password
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= 5) {
                user.setLockedUntil(Instant.now().plus(15, ChronoUnit.MINUTES));
                log.warn("Account {} locked for 15 minutes due to 5 failed login attempts", user.getEmail());
            }
            userRepository.save(user);
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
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

        List<Membership> memberships = membershipRepository.findByUserId(user.getId());
        if (memberships.isEmpty()) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "User does not belong to any tenant");
        }

        Membership active = memberships.get(0);
        String accessToken = tokenProvider.generateToken(user, active.getTenant().getId(), active.getRole());
        String refreshToken = refreshTokenService.createRefreshToken(user, active.getTenant(), ip, userAgent);

        List<TenantDto> availableTenants = memberships.stream()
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

    @Transactional
    public LoginResponse verifyMfa(MfaVerifyRequest request, String ip, String userAgent) {
        UUID userId = parseMfaToken(request.getMfaToken());
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        boolean verified = false;
        if (request.getCode() != null && !request.getCode().isBlank()) {
            verified = totpService.verifyCode(user.getMfaSecret(), request.getCode());
        } else if (request.getRecoveryCode() != null && !request.getRecoveryCode().isBlank()) {
            String code = request.getRecoveryCode().trim().toUpperCase();
            List<String> codes = new ArrayList<>(user.getRecoveryCodes());
            if (codes.remove(code)) {
                user.setRecoveryCodes(codes);
                userRepository.save(user);
                verified = true;
                log.info("User {} used a recovery code. Remaining codes: {}", user.getEmail(), codes.size());
            }
        }

        if (!verified) {
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid 2FA code or recovery code");
        }

        List<Membership> memberships = membershipRepository.findByUserId(user.getId());
        Membership active = memberships.get(0);

        String accessToken = tokenProvider.generateToken(user, active.getTenant().getId(), active.getRole());
        String refreshToken = refreshTokenService.createRefreshToken(user, active.getTenant(), ip, userAgent);

        List<TenantDto> availableTenants = memberships.stream()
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

    @Transactional
    public LoginResponse refreshToken(RefreshTokenRequest request, String ip, String userAgent) {
        var result = refreshTokenService.rotateRefreshToken(request.getRefreshToken(), ip, userAgent);

        Membership membership = membershipRepository.findByTenantIdAndUserId(result.tenant().getId(), result.user().getId())
                .orElse(new Membership(result.tenant(), result.user(), TenantRole.VIEWER));

        String newAccessToken = tokenProvider.generateToken(result.user(), result.tenant().getId(), membership.getRole());

        List<TenantDto> availableTenants = membershipRepository.findByUserId(result.user().getId()).stream()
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

    @Transactional(readOnly = true)
    public MfaSetupResponse setupMfa(UUID userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        String secret = totpService.generateSecret();
        String qrUri = totpService.getQrCodeUri(secret, user.getEmail());
        List<String> recoveryCodes = totpService.generateRecoveryCodes();

        return MfaSetupResponse.builder()
                .secret(secret)
                .qrCodeUri(qrUri)
                .recoveryCodes(recoveryCodes)
                .build();
    }

    @Transactional
    public void enableMfa(UUID userId, MfaEnableRequest request) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        if (!totpService.verifyCode(request.getSecret(), request.getCode())) {
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Verification code is incorrect");
        }

        user.setMfaSecret(request.getSecret());
        user.setMfaEnabled(true);
        user.setRecoveryCodes(request.getRecoveryCodes());
        userRepository.save(user);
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
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(userId.toString())
                .claim("type", "MFA_TICKET")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 5 * 60 * 1000))
                .signWith(key)
                .compact();
    }

    private UUID parseMfaToken(String mfaToken) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
            var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(mfaToken).getPayload();
            if (!"MFA_TICKET".equals(claims.get("type"))) {
                throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid MFA token type");
            }
            return UUID.fromString(claims.getSubject());
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid or expired MFA token");
        }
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
