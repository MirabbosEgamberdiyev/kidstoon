package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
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
@Table(name = "webhook_subscription")
public class WebhookSubscription extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "url", nullable = false, length = 1024)
    private String url;

    @Column(name = "secret", nullable = false, length = 64)
    private String secret;

    @Column(name = "events", nullable = false, length = 255)
    @Builder.Default
    private String events = "job.completed,job.failed,video.published";

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;
}
