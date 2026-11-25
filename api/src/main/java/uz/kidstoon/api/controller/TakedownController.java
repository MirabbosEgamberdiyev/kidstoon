package uz.kidstoon.api.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.TakedownResponse;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.TakedownSubmitRequest;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.TakedownRequest;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.TakedownRequestRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@RestController
@RequestMapping("/api/v1/public/takedowns")
@RequiredArgsConstructor
public class TakedownController {

    private final TakedownRequestRepository takedownRepository;
    private final DistributionTargetRepository targetRepository;
    private final VideoJobRepository jobRepository;

    private static final Pattern YT_ID_PATTERN = Pattern.compile("(?:v=|youtu\\.be/|embed/)([a-zA-Z0-9_-]{11})");

    /**
     * Public copyright, trademark, and DMCA takedown submission endpoint.
     */
    @PostMapping
    @Transactional
    public ResponseEntity<TakedownResponse> submitTakedown(@Valid @RequestBody TakedownSubmitRequest request) {
        log.info("Received takedown report from {} ({}) for work '{}'",
                request.getClaimantName(), request.getClaimantEmail(), request.getCopyrightedWorkTitle());

        if (!Boolean.TRUE.equals(request.getStatementGoodFaith()) || !Boolean.TRUE.equals(request.getStatementAccuracy())) {
            throw new KidsToonException(
                    ErrorCode.VALIDATION_FAILED,
                    "Both the statement of good faith and statement of accuracy under penalty of perjury must be accepted."
            );
        }

        String infringingUrl = request.getInfringingUrl().trim();
        String extractedYtId = extractYouTubeId(infringingUrl);

        DistributionTarget matchedTarget = null;
        VideoJob matchedJob = null;

        if (extractedYtId != null) {
            List<DistributionTarget> targets = targetRepository.findAll().stream()
                    .filter(t -> extractedYtId.equalsIgnoreCase(t.getYoutubeVideoId()))
                    .toList();
            if (!targets.isEmpty()) {
                matchedTarget = targets.get(0);
                matchedJob = matchedTarget.getJob();
            }
        }

        // Create Takedown Request record
        TakedownRequest takedown = TakedownRequest.builder()
                .tenant(matchedJob != null ? matchedJob.getTenant() : null)
                .job(matchedJob)
                .youtubeVideoId(extractedYtId)
                .claimantName(request.getClaimantName().trim())
                .claimantEmail(request.getClaimantEmail().trim().toLowerCase())
                .organization(request.getOrganization() != null ? request.getOrganization().trim() : null)
                .copyrightedWorkTitle(request.getCopyrightedWorkTitle().trim())
                .infringingUrl(infringingUrl)
                .statementGoodFaith(true)
                .statementAccuracy(true)
                .digitalSignature(request.getDigitalSignature().trim())
                .status("PENDING")
                .build();

        takedown = takedownRepository.save(takedown);

        // Preemptively flag target content during review
        if (matchedTarget != null) {
            matchedTarget.setTakedownFlagged(true);
            matchedTarget.setTakedownReason("Pending DMCA/Copyright review (Ticket #" + takedown.getId() + ")");
            targetRepository.save(matchedTarget);
            log.warn("DistributionTarget {} flagged for pending takedown review", matchedTarget.getId());
        }

        return ResponseEntity.ok(TakedownResponse.builder()
                .id(takedown.getId())
                .status(takedown.getStatus())
                .claimantName(takedown.getClaimantName())
                .copyrightedWorkTitle(takedown.getCopyrightedWorkTitle())
                .infringingUrl(takedown.getInfringingUrl())
                .youtubeVideoId(extractedYtId)
                .createdAt(takedown.getCreatedAt())
                .message("Takedown report registered successfully. Ticket ID: " + takedown.getId() + ". Our Trust & Safety team will review the claim.")
                .build());
    }

    private String extractYouTubeId(String url) {
        if (url == null) return null;
        Matcher matcher = YT_ID_PATTERN.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}
