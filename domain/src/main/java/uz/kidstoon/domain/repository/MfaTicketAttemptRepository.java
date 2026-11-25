package uz.kidstoon.domain.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.MfaTicketAttempt;

import java.util.Optional;

@Repository
public interface MfaTicketAttemptRepository extends JpaRepository<MfaTicketAttempt, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MfaTicketAttempt m WHERE m.jti = :jti")
    Optional<MfaTicketAttempt> findWithLockByJti(@Param("jti") String jti);
}
