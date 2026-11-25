package uz.kidstoon.api.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import uz.kidstoon.api.security.StaffImpersonationAuditInterceptor;

@Configuration
@RequiredArgsConstructor
public class ApiWebMvcConfig implements WebMvcConfigurer {

    private final StaffImpersonationAuditInterceptor impersonationAuditInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(impersonationAuditInterceptor)
                .addPathPatterns("/api/v1/**");
    }
}
