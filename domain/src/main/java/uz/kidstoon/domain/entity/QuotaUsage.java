package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "quota_usage")
public class QuotaUsage extends BaseEntity {

    @Column(name = "gcp_project_id", nullable = false, length = 100)
    private String gcpProjectId;

    @Column(name = "usage_date_pt", nullable = false)
    private LocalDate usageDatePt;

    @Column(name = "units_used", nullable = false)
    @Builder.Default
    private Integer unitsUsed = 0;

    @Column(name = "units_limit", nullable = false)
    @Builder.Default
    private Integer unitsLimit = 10000;

    public boolean canConsume(int units) {
        return (this.unitsUsed + units) <= this.unitsLimit;
    }

    public void consume(int units) {
        this.unitsUsed += units;
    }
}
