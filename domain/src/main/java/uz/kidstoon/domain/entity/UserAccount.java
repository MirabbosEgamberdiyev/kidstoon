package uz.kidstoon.domain.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uz.kidstoon.common.enums.UserAccountStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "user_account")
public class UserAccount extends BaseEntity {

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    @Column(name = "email_verified", nullable = false)
    @Builder.Default
    private boolean emailVerified = false;

    @JsonIgnore
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "phone", length = 50)
    private String phone;

    @Column(name = "locale", nullable = false, length = 10)
    @Builder.Default
    private String locale = "uz";

    @Column(name = "timezone", nullable = false, length = 50)
    @Builder.Default
    private String timezone = "Asia/Tashkent";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    private UserAccountStatus status = UserAccountStatus.ACTIVE;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "mfa_enabled", nullable = false)
    @Builder.Default
    private boolean mfaEnabled = false;

    @JsonIgnore
    @Column(name = "mfa_secret", columnDefinition = "TEXT")
    private String mfaSecret;

    @JsonIgnore
    @Column(name = "pending_mfa_secret", columnDefinition = "TEXT")
    private String pendingMfaSecret;

    @Column(name = "mfa_last_used_step")
    private Long mfaLastUsedStep;

    @JsonIgnore
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "recovery_codes", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> recoveryCodes = new ArrayList<>();

    @JsonIgnore
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "pending_recovery_codes", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> pendingRecoveryCodes = new ArrayList<>();

    @Column(name = "marketing_consent", nullable = false)
    @Builder.Default
    private boolean marketingConsent = false;

    @Column(name = "terms_accepted_version", nullable = false, length = 20)
    @Builder.Default
    private String termsAcceptedVersion = "1.0";

    @Column(name = "terms_accepted_at", nullable = false)
    @Builder.Default
    private Instant termsAcceptedAt = Instant.now();

    @Column(name = "age_confirmed_18_plus", nullable = false)
    @Builder.Default
    private boolean ageConfirmed18Plus = true;

    @Column(name = "failed_login_attempts", nullable = false)
    @Builder.Default
    private int failedLoginAttempts = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "telegram_chat_id")
    private Long telegramChatId;

    @Column(name = "telegram_username", length = 100)
    private String telegramUsername;
}
