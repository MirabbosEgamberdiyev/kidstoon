package uz.kidstoon.api.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TakedownControllerTest {

    @Mock
    private TakedownRequestRepository takedownRepository;

    @Mock
    private DistributionTargetRepository targetRepository;

    @Mock
    private VideoJobRepository jobRepository;

    @InjectMocks
    private TakedownController takedownController;

    @Test
    void submitTakedown_ValidRequest_RegistersSuccessfullyAndFlagsTarget() {
        UUID takedownId = UUID.randomUUID();
        DistributionTarget target = DistributionTarget.builder()
                .youtubeVideoId("dQw4w9WgXcQ")
                .job(VideoJob.builder().topic("Sample Cartoon").build())
                .build();

        when(targetRepository.findFirstByYoutubeVideoIdIgnoreCase("dQw4w9WgXcQ"))
                .thenReturn(java.util.Optional.of(target));
        when(takedownRepository.save(any(TakedownRequest.class))).thenAnswer(invocation -> {
            TakedownRequest req = invocation.getArgument(0);
            req.setId(takedownId);
            return req;
        });

        TakedownSubmitRequest request = TakedownSubmitRequest.builder()
                .claimantName("John Doe")
                .claimantEmail("john@example.com")
                .organization("Animation Studio Ltd")
                .copyrightedWorkTitle("Original Character Design")
                .infringingUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
                .statementGoodFaith(true)
                .statementAccuracy(true)
                .digitalSignature("John Doe")
                .build();

        ResponseEntity<TakedownResponse> response = takedownController.submitTakedown(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getId()).isEqualTo(takedownId);
        assertThat(response.getBody().getStatus()).isEqualTo("PENDING");
        assertThat(target.isTakedownFlagged()).isTrue();

        verify(takedownRepository).save(any(TakedownRequest.class));
        verify(targetRepository).save(target);
    }

    @Test
    void submitTakedown_MissingGoodFaithStatement_ThrowsValidationError() {
        TakedownSubmitRequest request = TakedownSubmitRequest.builder()
                .claimantName("John Doe")
                .claimantEmail("john@example.com")
                .copyrightedWorkTitle("Original Work")
                .infringingUrl("https://youtube.com/watch?v=123")
                .statementGoodFaith(false)
                .statementAccuracy(true)
                .digitalSignature("John Doe")
                .build();

        assertThatThrownBy(() -> takedownController.submitTakedown(request))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> {
                    KidsToonException kte = (KidsToonException) ex;
                    assertThat(kte.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }
}
