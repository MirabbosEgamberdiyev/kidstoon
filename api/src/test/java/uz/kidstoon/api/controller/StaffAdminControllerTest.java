package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffAdminControllerTest {

    @Mock
    private StaffService staffService;

    @Mock
    private JobStageRunRepository stageRunRepository;

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private VideoJobRepository videoJobRepository;

    @Mock
    private DistributionTargetRepository distributionTargetRepository;

    @Mock
    private OutboxService outboxService;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private PaymentOrderRepository paymentOrderRepository;

    @InjectMocks
    private StaffAdminController controller;

    private UUID staffId;
    private UUID tenantId;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        staffId = UUID.randomUUID();
        tenantId = UUID.randomUUID();
        TenantContextHolder.setContext(TenantContext.builder()
                .tenantId(tenantId)
                .staffId(staffId)
                .isStaff(true)
                .build());

        request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.100");
    }

    @Test
    @DisplayName("getOverview computes and aggregates system-wide KPIs")
    void testGetOverview() {
        when(appUserRepository.count()).thenReturn(150L);
        Tenant activeTenant = Tenant.builder().name("Active T").build();
        activeTenant.setStatus(TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(activeTenant));

        VideoJob job = VideoJob.builder().topic("Cartoon 1").status(JobStatus.COMPLETED).build();
        when(videoJobRepository.findAll()).thenReturn(List.of(job));
        when(stageRunRepository.findByStatusOrderByCreatedAtDesc(StageStatus.FAILED)).thenReturn(List.of());
        when(paymentOrderRepository.findAll()).thenReturn(List.of());

        ResponseEntity<Map<String, Object>> response = controller.getOverview();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("totalUsers")).isEqualTo(150L);
        assertThat(body.get("totalTenants")).isEqualTo(1L);
        assertThat(body.get("activeTenants")).isEqualTo(1L);
        assertThat(body.get("jobsSuccessRate")).isEqualTo(100.0);
    }

    @Test
    @DisplayName("listTenants delegates to staffService")
    void testListTenants() {
        TenantSummaryDto tenant = TenantSummaryDto.builder().id(UUID.randomUUID()).name("T1").build();
        when(staffService.listAllTenants()).thenReturn(List.of(tenant));

        ResponseEntity<List<TenantSummaryDto>> response = controller.listTenants();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).hasSize(1);
    }

    @Test
    @DisplayName("suspendTenant calls staffService with audit reason")
    void testSuspendTenant() {
        StaffTenantActionRequest req = new StaffTenantActionRequest();
        req.setReason("Violation of child-safety policy terms");

        ResponseEntity<Map<String, String>> response = controller.suspendTenant(tenantId, req, request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        verify(staffService).suspendTenant(eq(tenantId), eq("Violation of child-safety policy terms"), eq(staffId), eq("192.168.1.100"));
    }

    @Test
    @DisplayName("impersonateTenant returns token from staffService")
    void testImpersonateTenant() {
        StaffImpersonateRequest req = new StaffImpersonateRequest();
        req.setTargetTenantId(tenantId);
        req.setReason("Investigating support ticket #1234");

        when(staffService.impersonateTenant(any(), eq(staffId), eq("192.168.1.100")))
                .thenReturn("mock-impersonation-jwt");

        ResponseEntity<Map<String, String>> response = controller.impersonateTenant(req, request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("token")).isEqualTo("mock-impersonation-jwt");
        assertThat(response.getBody().get("mode")).isEqualTo("READ_ONLY_SUPPORT");
    }

    @Test
    @DisplayName("toggleUserStatus toggles active state of end-user")
    void testToggleUserStatus() {
        UUID userId = UUID.randomUUID();
        AppUser user = AppUser.builder().email("creator@kidstoon.uz").displayName("Creator").active(true).build();
        user.setId(userId);

        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        when(appUserRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseEntity<StaffTenantUserDto> response = controller.toggleUserStatus(userId);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isActive()).isFalse();
    }

    @Test
    @DisplayName("retryStage resets status to PENDING and publishes StageExecutionEvent")
    void testRetryStage() {
        UUID runId = UUID.randomUUID();
        VideoJob job = VideoJob.builder().topic("Failed Job").priority(1).build();
        job.setId(UUID.randomUUID());

        JobStageRun run = JobStageRun.builder()
                .job(job)
                .stage(StageType.IMAGES)
                .status(StageStatus.FAILED)
                .attempt(1)
                .build();
        run.setId(runId);

        when(stageRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(stageRunRepository.save(any(JobStageRun.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseEntity<Map<String, Object>> response = controller.retryStage(runId);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().get("status")).isEqualTo("RE_QUEUED");
        assertThat(response.getBody().get("attempt")).isEqualTo(2);

        verify(outboxService).publishEvent(eq("StageExecutionEvent"), any(), any());
    }

    @Test
    @DisplayName("getYouTubeQuota calculates usage and returns reset schedule")
    void testGetYouTubeQuota() {
        when(distributionTargetRepository.countUploadsSince(any(), any())).thenReturn(3L);

        ResponseEntity<Map<String, Object>> response = controller.getYouTubeQuota();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("gcpProject")).isEqualTo("kidstoon-studio-prod");
        assertThat(body.get("uploadsTodayCount")).isEqualTo(3L);
        assertThat(body.get("quotaUsedEstimate")).isEqualTo(4800L);
    }

    @Test
    @DisplayName("getFeatureFlags and updateFeatureFlag manage dynamic runtime toggles")
    void testFeatureFlags() {
        ResponseEntity<Map<String, Boolean>> getResp = controller.getFeatureFlags();
        assertThat(getResp.getBody()).isNotNull();

        ResponseEntity<Map<String, Boolean>> updateResp = controller.updateFeatureFlag(
                "BETA_VOICE_CLONING",
                Map.of("enabled", true)
        );

        assertThat(updateResp.getBody()).isNotNull();
        assertThat(updateResp.getBody().get("BETA_VOICE_CLONING")).isTrue();
    }
}
