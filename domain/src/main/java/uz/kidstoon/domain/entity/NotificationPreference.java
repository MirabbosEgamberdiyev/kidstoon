package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "notification_preference", uniqueConstraints = {
        @UniqueConstraint(name = "uq_notification_preference", columnNames = {"user_id", "channel", "event_type"})
})
public class NotificationPreference extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Column(name = "channel", nullable = false, length = 32)
    private String channel; // IN_APP, EMAIL, TELEGRAM

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType; // JOB_COMPLETED, JOB_FAILED, APPROVAL_NEEDED, LOW_CREDITS, CHANNEL_RECONNECT, SECURITY_ALERT

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;
}
