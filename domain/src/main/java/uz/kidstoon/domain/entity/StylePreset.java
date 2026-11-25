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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "style_preset")
public class StylePreset extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "image_style_suffix", nullable = false, columnDefinition = "TEXT")
    private String imageStyleSuffix;

    @Column(name = "negative_prompt", nullable = false, columnDefinition = "TEXT")
    private String negativePrompt;

    @Column(name = "music_style", nullable = false)
    private String musicStyle;

    @Column(name = "motion_style", nullable = false)
    private String motionStyle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "aspect_defaults", nullable = false, columnDefinition = "JSONB")
    @Builder.Default
    private String aspectDefaults = "{}";
}
