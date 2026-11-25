package uz.kidstoon.api.controller.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.NotificationDtos.NotificationItemResponse;
import uz.kidstoon.api.dto.NotificationDtos.NotificationListResponse;
import uz.kidstoon.api.dto.NotificationDtos.NotificationPreferenceDto;
import uz.kidstoon.api.dto.NotificationDtos.TelegramPairingResponse;
import uz.kidstoon.api.dto.NotificationDtos.UpdateNotificationPreferencesRequest;
import uz.kidstoon.api.notification.TelegramNotificationService;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.NotificationPreference;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.NotificationPreferenceRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final TenantRepository tenantRepository;
    private final UserAccountRepository userAccountRepository;
    private final TelegramNotificationService telegramService;

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<NotificationListResponse> listNotifications(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID tenantId = getTenantId(principal);
        UUID userId = principal != null ? principal.getId() : null;

        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.min(size, 100));
        Page<Notification> notificationPage = userId != null
                ? notificationRepository.findByTenantIdAndUserIdOrderByCreatedAtDesc(tenantId, userId, pageRequest)
                : notificationRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageRequest);

        long unreadCount = userId != null
                ? notificationRepository.countByTenantIdAndUserIdAndReadFalse(tenantId, userId)
                : notificationRepository.countByTenantIdAndReadFalse(tenantId);

        List<NotificationItemResponse> items = notificationPage.getContent().stream()
                .map(n -> NotificationItemResponse.builder()
                        .id(n.getId())
                        .title(n.getTitle())
                        .message(n.getMessage())
                        .type(n.getType())
                        .read(n.isRead())
                        .metadataJson(n.getMetadataJson())
                        .createdAt(n.getCreatedAt())
                        .build())
                .toList();

        return ResponseEntity.ok(NotificationListResponse.builder()
                .items(items)
                .totalElements(notificationPage.getTotalElements())
                .totalPages(notificationPage.getTotalPages())
                .currentPage(notificationPage.getNumber())
                .unreadCount(unreadCount)
                .build());
    }

    @PostMapping("/{id}/read")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<Void> markAsRead(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = getTenantId(principal);
        if (tenantId == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Tenant context required");
        }
        Notification notification = notificationRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Notification not found: " + id));

        notification.setRead(true);
        notificationRepository.save(notification);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<Void> markAllAsRead(@AuthenticationPrincipal UserPrincipal principal) {
        UUID tenantId = getTenantId(principal);
        UUID userId = principal != null ? principal.getId() : null;

        notificationRepository.markAllAsRead(tenantId, userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/preferences")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<List<NotificationPreferenceDto>> getPreferences(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            return ResponseEntity.ok(List.of());
        }

        List<NotificationPreferenceDto> prefs = preferenceRepository.findByUserId(principal.getId()).stream()
                .map(p -> NotificationPreferenceDto.builder()
                        .channel(p.getChannel())
                        .eventType(p.getEventType())
                        .enabled(p.isEnabled())
                        .build())
                .toList();

        return ResponseEntity.ok(prefs);
    }

    @PutMapping("/preferences")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<Void> updatePreferences(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody UpdateNotificationPreferencesRequest request
    ) {
        if (principal == null || principal.getId() == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "User must be authenticated");
        }

        UUID tenantId = getTenantId(principal);
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found"));
        UserAccount user = userAccountRepository.findById(principal.getId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        if (request.getPreferences() != null) {
            for (NotificationPreferenceDto dto : request.getPreferences()) {
                NotificationPreference pref = preferenceRepository
                        .findByUserIdAndChannelAndEventType(user.getId(), dto.getChannel(), dto.getEventType())
                        .orElseGet(() -> NotificationPreference.builder()
                                .tenant(tenant)
                                .user(user)
                                .channel(dto.getChannel())
                                .eventType(dto.getEventType())
                                .build());
                pref.setEnabled(dto.isEnabled());
                preferenceRepository.save(pref);
            }
        }

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/telegram/token")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<TelegramPairingResponse> getTelegramPairingToken(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "User must be authenticated");
        }
        return ResponseEntity.ok(telegramService.generatePairingToken(principal.getId()));
    }

    @DeleteMapping("/telegram")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    public ResponseEntity<Void> unlinkTelegram(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getId() == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "User must be authenticated");
        }
        telegramService.unlinkTelegram(principal.getId());
        return ResponseEntity.noContent().build();
    }

    private UUID getTenantId(UserPrincipal principal) {
        return principal != null && principal.getTenantId() != null
                ? principal.getTenantId()
                : TenantContextHolder.getTenantId().orElse(null);
    }
}
