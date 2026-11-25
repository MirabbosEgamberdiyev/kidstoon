package uz.kidstoon.api.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.UserAccount;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Component
public class JwtTokenProvider {

    private final SecretKey secretKey;
    private final long tokenValidityInMilliseconds;

    public JwtTokenProvider(
            @Value("${kidstoon.jwt.secret:KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!}") String secret,
            @Value("${kidstoon.jwt.validity-hours:1}") long validityHours
    ) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.tokenValidityInMilliseconds = validityHours * 3600 * 1000;
    }

    public String generateToken(UserAccount user, UUID tenantId, TenantRole role) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + tokenValidityInMilliseconds);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId().toString())
                .claim("displayName", user.getDisplayName())
                .claim("tenantId", tenantId != null ? tenantId.toString() : null)
                .claim("tenantRole", role != null ? role.name() : null)
                .claim("isStaff", false)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey)
                .compact();
    }

    public String generateStaffToken(StaffUser staff) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + tokenValidityInMilliseconds);

        return Jwts.builder()
                .subject(staff.getEmail())
                .claim("userId", staff.getId().toString())
                .claim("displayName", staff.getDisplayName())
                .claim("isStaff", true)
                .claim("staffRole", staff.getRole().name())
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey)
                .compact();
    }

    // Legacy support
    public String generateToken(AppUser user) {
        Date now = new Date();
        Date validity = new Date(now.getTime() + tokenValidityInMilliseconds);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId().toString())
                .claim("displayName", user.getDisplayName())
                .claim("role", user.getRole().name())
                .claim("tenantId", "00000000-0000-0000-0000-000000000001")
                .claim("tenantRole", "OWNER")
                .claim("isStaff", false)
                .issuedAt(now)
                .expiration(validity)
                .signWith(secretKey)
                .compact();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    public Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String getUsernameFromToken(String token) {
        return getClaims(token).getSubject();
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
