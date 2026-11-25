package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.PlanCode;
import uz.kidstoon.domain.entity.Plan;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlanRepository extends JpaRepository<Plan, UUID> {
    Optional<Plan> findByCode(PlanCode code);
    List<Plan> findByActiveTrueOrderByPriorityAsc();
}
