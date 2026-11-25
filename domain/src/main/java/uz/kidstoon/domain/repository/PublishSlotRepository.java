package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.PublishSlot;

import java.util.List;
import java.util.UUID;

@Repository
public interface PublishSlotRepository extends JpaRepository<PublishSlot, UUID> {
    List<PublishSlot> findByChannelIdAndActiveTrue(UUID channelId);
    List<PublishSlot> findByChannelId(UUID channelId);
    List<PublishSlot> findByChannelIdAndTenantId(UUID channelId, UUID tenantId);
}
