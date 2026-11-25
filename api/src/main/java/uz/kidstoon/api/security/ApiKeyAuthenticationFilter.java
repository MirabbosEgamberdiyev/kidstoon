package uz.kidstoon.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.ApiKey;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String API_KEY_HEADER = "X-API-Key";
    private final ApiKeyService apiKeyService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String rawKey = request.getHeader(API_KEY_HEADER);

        if (rawKey != null && !rawKey.isBlank() && SecurityContextHolder.getContext().getAuthentication() == null) {
            Optional<ApiKey> apiKeyOpt = apiKeyService.authenticateKey(rawKey.trim());
            if (apiKeyOpt.isPresent()) {
                ApiKey key = apiKeyOpt.get();
                TenantContextHolder.setContext(TenantContext.builder().tenantId(key.getTenant().getId()).build());

                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                authorities.add(new SimpleGrantedAuthority("ROLE_API_CLIENT"));
                authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
                if (key.getScopes() != null) {
                    for (String scope : key.getScopes().split(",")) {
                        authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope.trim()));
                    }
                }

                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        "api-key:" + key.getKeyPrefix(),
                        null,
                        authorities
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
                log.debug("Authenticated via API Key {} for tenant {}", key.getId(), key.getTenant().getId());
            } else {
                log.warn("Invalid or expired API Key provided in header");
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (rawKey != null && !rawKey.isBlank()) {
                TenantContextHolder.clear();
            }
        }
    }
}
