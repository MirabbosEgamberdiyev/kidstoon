package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "content_denylist")
public class ContentDenylist extends BaseEntity {

    @Column(name = "term", nullable = false, unique = true, length = 255)
    private String term;

    @Column(name = "category", nullable = false, length = 64)
    @Builder.Default
    private String category = "TRADEMARK"; // TRADEMARK, COPYRIGHT, CHILD_SAFETY, DECEPTIVE_METADATA

    @Column(name = "severity", nullable = false, length = 32)
    @Builder.Default
    private String severity = "BLOCK"; // BLOCK, WARN

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;
}
