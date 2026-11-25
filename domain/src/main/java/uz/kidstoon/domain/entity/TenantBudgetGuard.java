package uz.kidstoon.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "tenant_budget_guard")
public class TenantBudgetGuard extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false, unique = true)
    private Tenant tenant;

    @Column(name = "daily_budget_usd", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal dailyBudgetUsd = new BigDecimal("50.00");

    @Column(name = "monthly_budget_usd", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal monthlyBudgetUsd = new BigDecimal("500.00");

    @Column(name = "current_day_spent_usd", nullable = false, precision = 10, scale = 4)
    @Builder.Default
    private BigDecimal currentDaySpentUsd = BigDecimal.ZERO;

    @Column(name = "current_month_spent_usd", nullable = false, precision = 10, scale = 4)
    @Builder.Default
    private BigDecimal currentMonthSpentUsd = BigDecimal.ZERO;

    @Column(name = "last_spend_at")
    private Instant lastSpendAt;

    public void recordSpend(BigDecimal spend) {
        if (spend == null || spend.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        this.currentDaySpentUsd = (this.currentDaySpentUsd == null ? BigDecimal.ZERO : this.currentDaySpentUsd).add(spend);
        this.currentMonthSpentUsd = (this.currentMonthSpentUsd == null ? BigDecimal.ZERO : this.currentMonthSpentUsd).add(spend);
        this.lastSpendAt = Instant.now();
    }

    public boolean isDailyBudgetExceeded(BigDecimal additionalSpend) {
        BigDecimal total = (this.currentDaySpentUsd == null ? BigDecimal.ZERO : this.currentDaySpentUsd)
                .add(additionalSpend != null ? additionalSpend : BigDecimal.ZERO);
        return total.compareTo(this.dailyBudgetUsd) > 0;
    }

    public boolean isMonthlyBudgetExceeded(BigDecimal additionalSpend) {
        BigDecimal total = (this.currentMonthSpentUsd == null ? BigDecimal.ZERO : this.currentMonthSpentUsd)
                .add(additionalSpend != null ? additionalSpend : BigDecimal.ZERO);
        return total.compareTo(this.monthlyBudgetUsd) > 0;
    }
}
