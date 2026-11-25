package uz.kidstoon.api.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.UserAccount;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
public class JwtTokenProvider {

    public static final String TYP_ACCESS = "access";
    public static final String TYP_MFA = "mfa";
    public static final String TYP_MFA_ENROLL = "mfa_enroll";
    public static final String TYP_IMPERSONATION = "impersonation";
    public static final String TYP_SSE = "sse";
    public static final String REQUIRED_ALG = "HS256";

    private static final Set<String> PROHIBITED_DEFAULTS = Set.of(
            "KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!",
            "super_secret_jwt_signing_key_kidstoon_2026_minimum_32_chars!"
    );

    private final SecretKey secretKey;
    private final long accessValidityMs;

    @Autowired
    public JwtTokenProvider(JwtProperties properties) {
        if (properties == null || properties.jwtSecret() == null || properties.jwtSecret().isBlank()) {
            throw new IllegalStateException("kidstoon.security.jwt-secret must be configured");
        }
        String rawSecret = properties.jwtSecret();
        if (PROHIBITED_DEFAULTS.contains(rawSecret)) {
            throw new IllegalStateException("kidstoon.security.jwt-secret cannot use a prohibited default value");
        }
        byte[] keyBytes = rawSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("kidstoon.security.jwt-secret must be at least 32 bytes (256 bits)");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessValidityMs = Duration.ofMinutes(properties.jwtAccessExpirationMinutes()).toMillis();
    }

    public String generateToken(UserAccount user, UUID tenantId, TenantRole role) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + accessValidityMs);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("typ", TYP_ACCESS)
                .claim("userId", user.getId().toString())
                .claim("displayName", user.getDisplayName())
                .claim("tenantId", tenantId != null ? tenantId.toString() : null)
                .claim("tenantRole", role != null ? role.name() : null)
                .claim("isStaff", false)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateStaffToken(StaffUser staff) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + accessValidityMs);

        return Jwts.builder()
                .subject(staff.getEmail())
                .claim("typ", TYP_ACCESS)
                .claim("userId", staff.getId().toString())
                .claim("displayName", staff.getDisplayName())
                .claim("isStaff", true)
                .claim("staffRole", staff.getRole().name())
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateMfaToken(UUID subjectId, String realm, String jti) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + Duration.ofMinutes(5).toMillis());

        return Jwts.builder()
                .id(jti)
                .subject(subjectId.toString())
                .claim("typ", TYP_MFA)
                .claim("realm", realm)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateStaffEnrollmentToken(UUID staffId, String jti, boolean pwdChangeRequired, boolean mfaEnrollRequired) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + Duration.ofMinutes(10).toMillis());

        return Jwts.builder()
                .id(jti)
                .subject(staffId.toString())
                .claim("typ", TYP_MFA_ENROLL)
                .claim("realm", "STAFF")
                .claim("pwdChangeRequired", pwdChangeRequired)
                .claim("mfaEnrollRequired", mfaEnrollRequired)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public String generateImpersonationToken(StaffUser staff, UUID targetTenantId, String auditReason) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + Duration.ofMinutes(15).toMillis());

        return Jwts.builder()
                .subject(staff.getEmail())
                .claim("typ", TYP_IMPERSONATION)
                .claim("userId", staff.getId().toString())
                .claim("staffId", staff.getId().toString())
                .claim("displayName", "Support Impersonation: " + staff.getDisplayName())
                .claim("tenantId", targetTenantId.toString())
                .claim("tenantRole", TenantRole.VIEWER.name())
                .claim("isStaff", false)
                .claim("impersonating", true)
                .claim("staffRole", staff.getRole().name())
                .claim("auditReason", auditReason)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public boolean validateToken(String token) {
        try {
            parseSignedClaimsStrict(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    public Claims parseAndVerifyType(String token, String... allowedTypes) {
        try {
            Claims claims = parseSignedClaimsStrict(token).getPayload();
            String typ = claims.get("typ", String.class);
            if (allowedTypes != null && allowedTypes.length > 0) {
                boolean matched = false;
                for (String expected : allowedTypes) {
                    if (expected.equals(typ)) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid token type");
                }
            }
            return claims;
        } catch (KidsToonException e) {
            throw e;
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid or expired token");
        }
    }

    public Claims getClaims(String token) {
        return parseSignedClaimsStrict(token).getPayload();
    }

    private Jws<Claims> parseSignedClaimsStrict(String token) {
        Jws<Claims> jws = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token);
        String alg = jws.getHeader().getAlgorithm();
        if (!REQUIRED_ALG.equalsIgnoreCase(alg)) {
            throw new JwtException("Disallowed JWT algorithm: " + alg);
        }
        return jws;
    }

    public String getTokenType(Claims claims) {
        return claims.get("typ", String.class);
    }

    public UUID getUserIdFromToken(String token) {
        String uid = getClaims(token).get("userId", String.class);
        return uid != null ? UUID.fromString(uid) : null;
    }

    public UUID getTenantIdFromToken(String token) {
        String tid = getClaims(token).get("tenantId", String.class);
        return tid != null ? UUID.fromString(tid) : null;
    }

    public TenantRole getTenantRoleFromToken(String token) {
        String role = getClaims(token).get("tenantRole", String.class);
        return role != null ? TenantRole.valueOf(role) : null;
    }

    public boolean isStaffFromToken(String token) {
        Boolean isStaff = getClaims(token).get("isStaff", Boolean.class);
        return Boolean.TRUE.equals(isStaff);
    }

    public StaffRole getStaffRoleFromToken(String token) {
        String role = getClaims(token).get("staffRole", String.class);
        return role != null ? StaffRole.valueOf(role) : null;
    }
}
