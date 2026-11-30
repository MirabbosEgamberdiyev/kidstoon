package uz.kidstoon.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantType;

import java.util.List;
import java.util.UUID;

public class AuthDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginRequest {
        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        private String email;

        @NotBlank(message = "{validation.password.required}")
        private String password;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SignUpRequest {
        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        private String email;

        @NotBlank(message = "{validation.password.required}")
        @Size(min = 8, message = "{validation.password.size}")
        private String password;

        @NotBlank(message = "{validation.displayName.required}")
        private String displayName;

        private String tenantName;

        @Builder.Default
        private boolean ageConfirmed18Plus = false;

        @Builder.Default
        private boolean termsAccepted = false;

        @Builder.Default
        private boolean marketingConsent = false;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateUserRequest {
        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        private String email;

        @NotBlank(message = "{validation.password.required}")
        private String password;

        @NotBlank(message = "{validation.displayName.required}")
        private String displayName;

        private uz.kidstoon.common.enums.UserRole role;
        private String locale;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateUserRequest {
        private String displayName;
        private uz.kidstoon.common.enums.UserRole role;
        private Boolean active;
        private String locale;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginResponse {
        private String token;
        @Builder.Default
        private String tokenType = "Bearer";
        private String refreshToken;
        private UserDto user;
        private TenantDto activeTenant;
        private List<TenantDto> availableTenants;
        private boolean mfaRequired;
        private String mfaToken;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserDto {
        private UUID id;
        private String email;
        private String displayName;
        private uz.kidstoon.common.enums.UserRole role;
        private String locale;
        private String timezone;
        private boolean emailVerified;
        private boolean mfaEnabled;
        private boolean active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TenantDto {
        private UUID id;
        private String name;
        private TenantType type;
        private TenantRole role;
        private String planId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MfaVerifyRequest {
        @NotBlank
        private String mfaToken;

        private String code;
        private String recoveryCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MfaSetupResponse {
        private String secret;
        private String qrCodeUri;
        private List<String> recoveryCodes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MfaEnableRequest {
        @NotBlank
        private String code;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ForgotPasswordRequest {
        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        private String email;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResetPasswordRequest {
        @NotBlank(message = "{validation.token.required}")
        private String token;

        @NotBlank(message = "{validation.password.required}")
        @Size(min = 8, message = "{validation.password.size}")
        private String newPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VerifyEmailRequest {
        @NotBlank(message = "{validation.token.required}")
        private String token;
    }


    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RefreshTokenRequest {
        @NotBlank
        private String refreshToken;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InviteMemberRequest {
        @NotBlank
        @Email
        private String email;

        @NotNull
        private TenantRole role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffLoginRequest {
        @NotBlank
        @Email
        private String email;

        @NotBlank
        private String password;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffMfaRequest {
        @NotBlank
        private String mfaToken;

        @NotBlank
        private String code;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffLoginResponse {
        private String step;
        private String accessToken;
        private String token;
        @Builder.Default
        private String tokenType = "Bearer";
        private UUID staffId;
        private String email;
        private String displayName;
        private StaffRole role;
        private StaffUserDto staff;
        private boolean mfaRequired;
        private boolean enrollmentRequired;
        private boolean mustChangePassword;
        private String mfaToken;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffEnrollSetupRequest {
        @NotBlank
        private String mfaToken;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffEnrollSetupResponse {
        private String qrCodeUri;
        private String secret;
        private boolean mustChangePassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffEnrollCompleteRequest {
        @NotBlank
        private String mfaToken;

        private String newPassword;

        @NotBlank
        private String code;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffImpersonateRequest {
        @NotNull
        private UUID targetTenantId;

        @NotBlank
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffUserDto {
        private UUID id;
        private String email;
        private String displayName;
        private StaffRole role;
        private uz.kidstoon.common.enums.StaffUserStatus status;
        private boolean mfaEnabled;
        private java.time.Instant lastLoginAt;
        private java.time.Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateStaffUserRequest {
        @NotBlank
        @Email
        private String email;

        @NotBlank
        @Size(min = 8)
        private String password;

        @NotBlank
        private String displayName;

        @NotNull
        private StaffRole role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateStaffRoleRequest {
        @NotNull
        private StaffRole role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateStaffStatusRequest {
        @NotNull
        private uz.kidstoon.common.enums.StaffUserStatus status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffTenantDetailResponse {
        private UUID id;
        private String name;
        private uz.kidstoon.common.enums.TenantType type;
        private String planId;
        private uz.kidstoon.common.enums.TenantStatus status;
        private String country;
        private int moderationViolationCount;
        private boolean flaggedForReview;
        private int concurrencyLimit;
        private int dailyYoutubeUploadsLimit;
        private Long creditBalance;
        private Long lifetimeCreditsGranted;
        private Long lifetimeCreditsSpent;
        private long memberCount;
        private long videoCount;
        private java.time.Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffTenantActionRequest {
        @NotBlank
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffChangePlanRequest {
        @NotBlank
        private String planId;

        @NotBlank
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TenantSummaryDto {
        private UUID id;
        private String name;
        private TenantType type;
        private String planId;
        private uz.kidstoon.common.enums.TenantStatus status;
        private String country;
        private int moderationViolationCount;
        private boolean flaggedForReview;
        private int concurrencyLimit;
        private int dailyYoutubeUploadsLimit;
        private java.time.Instant createdAt;
        private java.time.Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TenantMemberDto {
        private UUID id;
        private UUID userId;
        private String email;
        private String displayName;
        private TenantRole role;
        private String status;
        private java.time.Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvitationResponseDto {
        private UUID id;
        private UUID tenantId;
        private String email;
        private TenantRole role;
        private java.time.Instant expiresAt;
        private java.time.Instant acceptedAt;
        private java.time.Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StaffTenantUserDto {
        private UUID id;
        private String email;
        private String displayName;
        private String role;
        private String locale;
        private boolean active;
        private java.time.Instant createdAt;
    }
}
