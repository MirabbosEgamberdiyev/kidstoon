package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Invitation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    List<Invitation> findByTenantId(UUID tenantId);

    Optional<Invitation> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);

    Optional<Invitation> findByTokenHash(String tokenHash);
}
