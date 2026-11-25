package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Script;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ScriptRepository extends JpaRepository<Script, UUID> {
    List<Script> findByJobId(UUID jobId);
    List<Script> findByJobIdAndJobTenantId(UUID jobId, UUID tenantId);
    Optional<Script> findByJobIdAndLanguage(UUID jobId, String language);
}
