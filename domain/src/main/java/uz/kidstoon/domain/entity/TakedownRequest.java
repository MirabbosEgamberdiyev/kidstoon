package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "takedown_request")
public class TakedownRequest extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private VideoJob job;

    @Column(name = "youtube_video_id", length = 64)
    private String youtubeVideoId;

    @Column(name = "claimant_name", nullable = false, length = 255)
    private String claimantName;

    @Column(name = "claimant_email", nullable = false, length = 255)
    private String claimantEmail;

    @Column(name = "organization", length = 255)
    private String organization;

    @Column(name = "copyrighted_work_title", nullable = false, length = 500)
    private String copyrightedWorkTitle;

    @Column(name = "infringing_url", nullable = false, length = 1000)
    private String infringingUrl;

    @Column(name = "statement_good_faith", nullable = false)
    @Builder.Default
    private boolean statementGoodFaith = false;

    @Column(name = "statement_accuracy", nullable = false)
    @Builder.Default
    private boolean statementAccuracy = false;

    @Column(name = "digital_signature", nullable = false, length = 255)
    private String digitalSignature;

    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    private String status = "PENDING"; // PENDING, APPROVED, REJECTED, RESOLVED

    @Column(name = "staff_notes", columnDefinition = "TEXT")
    private String staffNotes;

    @Column(name = "reviewed_by_staff_id")
    private UUID reviewedByStaffId;
}
