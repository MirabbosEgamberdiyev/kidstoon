package uz.kidstoon.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RabbitTenantContextAspectTest {

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
    }

    @Test
    void bindTenantContext_setsAndClearsAroundRabbitListener() throws Throwable {
        UUID tenantId = UUID.randomUUID();
        RabbitTenantContextAspect aspect = new RabbitTenantContextAspect(new ObjectMapper(), mock(VideoJobRepository.class));

        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getArgs()).thenReturn(new Object[]{
                StageExecutionEvent.builder().jobId(UUID.randomUUID()).tenantId(tenantId).build()
        });

        AtomicReference<UUID> insideTenant = new AtomicReference<>();
        when(pjp.proceed()).thenAnswer(inv -> {
            insideTenant.set(TenantContextHolder.getTenantId().orElse(null));
            return "ok";
        });

        Object res = aspect.bindTenantContext(pjp);

        assertThat(res).isEqualTo("ok");
        assertThat(insideTenant.get()).isEqualTo(tenantId);
        assertThat(TenantContextHolder.getTenantId()).isEmpty();
    }
}
