package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import uz.kidstoon.common.enums.PlanCode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "plan")
public class Plan extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 64)
    private PlanCode code;

    @Column(name = "name_uz", nullable = false)
    private String nameUz;

    @Column(name = "name_ru", nullable = false)
    private String nameRu;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @Column(name = "monthly_price_uzs", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal monthlyPriceUzs = BigDecimal.ZERO;

    @Column(name = "monthly_price_usd", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal monthlyPriceUsd = BigDecimal.ZERO;

    @Column(name = "monthly_credits", nullable = false)
    @Builder.Default
    private Long monthlyCredits = 0L;

    @Column(name = "max_channels", nullable = false)
    @Builder.Default
    private Integer maxChannels = 1;

    @Column(name = "max_parallel_jobs", nullable = false)
    @Builder.Default
    private Integer maxParallelJobs = 1;

    @Column(name = "max_video_seconds", nullable = false)
    @Builder.Default
    private Integer maxVideoSeconds = 60;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "allowed_formats", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> allowedFormats = new ArrayList<>();

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private Integer priority = 1;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private Boolean active = true;
}
