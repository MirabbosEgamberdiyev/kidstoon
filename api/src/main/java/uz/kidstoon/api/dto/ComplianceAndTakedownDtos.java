package uz.kidstoon.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ComplianceAndTakedownDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TakedownSubmitRequest {
        @NotBlank(message = "Claimant full legal name is required")
        private String claimantName;

        @NotBlank(message = "Claimant email is required")
        @Email(message = "Invalid email address format")
        private String claimantEmail;

        private String organization;

        @NotBlank(message = "Title of the copyrighted or trademarked work is required")
        private String copyrightedWorkTitle;

        @NotBlank(message = "Infringing URL or content identifier is required")
        private String infringingUrl;

        @NotNull(message = "Statement of good faith is mandatory")
        private Boolean statementGoodFaith;

        @NotNull(message = "Statement of accuracy under penalty of perjury is mandatory")
        private Boolean statementAccuracy;

        @NotBlank(message = "Digital signature (full legal name) is required")
        private String digitalSignature;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TakedownResponse {
        private UUID id;
        private String status;
        private String claimantName;
        private String copyrightedWorkTitle;
        private String infringingUrl;
        private String youtubeVideoId;
        private Instant createdAt;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TakedownStaffActionRequest {
        @NotBlank(message = "Action must be APPROVE or REJECT")
        private String action; // APPROVE, REJECT

        @NotBlank(message = "Staff notes explaining the decision are mandatory")
        private String staffNotes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AccountDeletionRequest {
        @NotBlank(message = "Password or confirmation token is required for security verification")
        private String confirmation;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AccountDeletionResponse {
        private boolean success;
        private String message;
        private Instant scheduledPurgeAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DataSubjectExportResponse {
        private UUID exportId;
        private Instant exportedAt;
        private Map<String, Object> userProfile;
        private Map<String, Object> tenantDetails;
        private List<Map<String, Object>> channels;
        private List<Map<String, Object>> videoJobs;
        private List<Map<String, Object>> billingOrders;
        private List<Map<String, Object>> creditLedger;
        private List<Map<String, Object>> auditLogs;
    }
}
