package uz.kidstoon.api.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.AuthDtos.InvitationResponseDto;
import uz.kidstoon.api.dto.AuthDtos.InviteMemberRequest;
import uz.kidstoon.api.dto.AuthDtos.TenantMemberDto;
import uz.kidstoon.api.dto.AuthDtos.TenantSummaryDto;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.Invitation;
import uz.kidstoon.domain.entity.Membership;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.InvitationRepository;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenantRepository;
    private final MembershipRepository membershipRepository;
    private final InvitationRepository invitationRepository;
    private final UserAccountRepository userRepository;
    private final JwtTokenProvider tokenProvider;

    @Transactional(readOnly = true)
    public TenantSummaryDto getCurrentTenant() {
        UUID tenantId = TenantContextHolder.requireTenantId();
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));
        return toTenantSummaryDto(tenant);
    }

    @Transactional(readOnly = true)
    public List<TenantMemberDto> listCurrentTenantMembers() {
        UUID tenantId = TenantContextHolder.requireTenantId();
        return membershipRepository.findByTenantId(tenantId).stream()
                .map(m -> {
                    UserAccount u = m.getUser();
                    return TenantMemberDto.builder()
                            .id(m.getId())
                            .userId(u != null ? u.getId() : null)
                            .email(u != null ? u.getEmail() : null)
                            .displayName(u != null ? u.getDisplayName() : null)
                            .role(m.getRole())
                            .status(u != null && u.getStatus() != null ? u.getStatus().name() : null)
                            .createdAt(m.getCreatedAt())
                            .build();
                })
                .toList();
    }

    @Transactional
    public InvitationResponseDto inviteMember(InviteMemberRequest request) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        UUID callerUserId = TenantContextHolder.getContext().map(ctx -> ctx.getUserId()).orElse(null);

        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found"));

        // Only OWNER or ADMIN can invite members
        TenantRole callerRole = TenantContextHolder.getContext().map(ctx -> ctx.getTenantRole()).orElse(TenantRole.VIEWER);
        if (callerRole != TenantRole.OWNER && callerRole != TenantRole.ADMIN) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Only tenant owners and admins can invite new members");
        }

        UserAccount inviter = callerUserId != null ? userRepository.findById(callerUserId).orElse(null) : null;
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = HashUtils.sha256(rawToken.getBytes());

        Invitation invitation = Invitation.builder()
                .tenant(tenant)
                .email(request.getEmail().trim().toLowerCase())
                .role(request.getRole())
                .tokenHash(tokenHash)
                .invitedBy(inviter)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();

        Invitation saved = invitationRepository.save(invitation);
        return InvitationResponseDto.builder()
                .id(saved.getId())
                .tenantId(tenant.getId())
                .email(saved.getEmail())
                .role(saved.getRole())
                .expiresAt(saved.getExpiresAt())
                .acceptedAt(saved.getAcceptedAt())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    private TenantSummaryDto toTenantSummaryDto(Tenant tenant) {
        return TenantSummaryDto.builder()
                .id(tenant.getId())
                .name(tenant.getName())
                .type(tenant.getType())
                .planId(tenant.getPlanId())
                .status(tenant.getStatus())
                .country(tenant.getCountry())
                .moderationViolationCount(tenant.getModerationViolationCount())
                .flaggedForReview(tenant.isFlaggedForReview())
                .concurrencyLimit(tenant.getConcurrencyLimit())
                .dailyYoutubeUploadsLimit(tenant.getDailyYoutubeUploadsLimit())
                .createdAt(tenant.getCreatedAt())
                .updatedAt(tenant.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public String switchTenant(UUID targetTenantId) {
        UUID userId = TenantContextHolder.getContext().map(ctx -> ctx.getUserId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.UNAUTHORIZED, "User must be authenticated"));

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        Membership targetMembership = membershipRepository.findByTenantIdAndUserId(targetTenantId, userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.ACCESS_DENIED, "User is not a member of tenant " + targetTenantId));

        return tokenProvider.generateToken(user, targetTenantId, targetMembership.getRole());
    }
}
