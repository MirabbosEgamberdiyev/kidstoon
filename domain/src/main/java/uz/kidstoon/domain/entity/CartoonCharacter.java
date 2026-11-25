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
@Table(name = "cartoon_character")
public class CartoonCharacter extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "series_id", nullable = false)
    private Series series;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "visual_description_en", nullable = false, columnDefinition = "TEXT")
    private String visualDescriptionEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reference_asset_id")
    private Asset referenceAsset;

    @Column(name = "seed", nullable = false)
    @Builder.Default
    private Long seed = 42L;
}
