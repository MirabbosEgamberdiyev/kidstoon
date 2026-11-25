package uz.kidstoon.youtube.quota;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.util.TimeUtils;
import uz.kidstoon.domain.entity.QuotaUsage;
import uz.kidstoon.domain.repository.QuotaUsageRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuotaManagerTest {

    @Mock
    private QuotaUsageRepository quotaUsageRepository;

    @Mock
    private YouTubeProperties properties;

    @InjectMocks
    private QuotaManager quotaManager;

    private YouTubeProperties.QuotaConfig quotaProps;
    private final String projectId = "kidstoon-gcp-prod";
    private final LocalDate todayPt = TimeUtils.getPacificToday();

    @BeforeEach
    void setUp() {
        quotaProps = new YouTubeProperties.QuotaConfig();
        quotaProps.setDailyLimitPerProject(10000);
        quotaProps.setMethodCosts(Map.of(
                "videos.insert", 1600,
                "videos.list", 1,
                "thumbnails.set", 50
        ));
        when(properties.getQuota()).thenReturn(quotaProps);
    }

    @Test
    @DisplayName("Should successfully reserve quota when usage is within limits")
    void shouldReserveQuotaWhenWithinLimit() {
        QuotaUsage existing = QuotaUsage.builder()
                .gcpProjectId(projectId)
                .usageDatePt(todayPt)
                .unitsUsed(2000)
                .unitsLimit(10000)
                .build();

        when(quotaUsageRepository.findByProjectIdAndDateWithLock(eq(projectId), eq(todayPt)))
                .thenReturn(Optional.of(existing));

        boolean reserved = quotaManager.reserveQuota(projectId, "videos.insert");

        assertThat(reserved).isTrue();
        assertThat(existing.getUnitsUsed()).isEqualTo(3600); // 2000 + 1600
        verify(quotaUsageRepository).save(existing);
    }

    @Test
    @DisplayName("Should reject reservation when quota limit would be exceeded")
    void shouldRejectQuotaWhenExceeded() {
        QuotaUsage existing = QuotaUsage.builder()
                .gcpProjectId(projectId)
                .usageDatePt(todayPt)
                .unitsUsed(9000)
                .unitsLimit(10000)
                .build();

        when(quotaUsageRepository.findByProjectIdAndDateWithLock(eq(projectId), eq(todayPt)))
                .thenReturn(Optional.of(existing));

        // videos.insert costs 1600 -> 9000 + 1600 = 10600 > 10000 limit
        boolean reserved = quotaManager.reserveQuota(projectId, "videos.insert");

        assertThat(reserved).isFalse();
        assertThat(existing.getUnitsUsed()).isEqualTo(9000); // Unchanged
    }

    @Test
    @DisplayName("Should initialize new quota ledger row if none exists for today PT")
    void shouldInitializeQuotaRowIfMissing() {
        when(quotaUsageRepository.findByProjectIdAndDateWithLock(eq(projectId), eq(todayPt)))
                .thenReturn(Optional.empty());

        when(quotaUsageRepository.save(any(QuotaUsage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        boolean reserved = quotaManager.reserveQuota(projectId, "thumbnails.set");

        assertThat(reserved).isTrue();
    }

    @Test
    @DisplayName("Should refund reserved quota on release")
    void shouldReleaseQuotaOnFailure() {
        QuotaUsage existing = QuotaUsage.builder()
                .gcpProjectId(projectId)
                .usageDatePt(todayPt)
                .unitsUsed(3000)
                .unitsLimit(10000)
                .build();

        when(quotaUsageRepository.findByProjectIdAndDateWithLock(eq(projectId), eq(todayPt)))
                .thenReturn(Optional.of(existing));

        quotaManager.releaseQuota(projectId, "videos.insert");

        assertThat(existing.getUnitsUsed()).isEqualTo(1400); // 3000 - 1600
        verify(quotaUsageRepository).save(existing);
    }
}
