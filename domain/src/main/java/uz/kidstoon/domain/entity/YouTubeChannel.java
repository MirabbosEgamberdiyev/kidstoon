package uz.kidstoon.domain.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "youtube_channel")
public class YouTubeChannel extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "youtube_account_id", nullable = false)
    private YouTubeAccount account;

    @Column(name = "channel_id", nullable = false, unique = true, length = 100)
    private String channelId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "handle", length = 100)
    private String handle;

    @Column(name = "default_language", nullable = false, length = 10)
    @Builder.Default
    private String defaultLanguage = "uz";

    @Column(name = "default_privacy", nullable = false, length = 30)
    @Builder.Default
    private String defaultPrivacy = "private";

    @Column(name = "made_for_kids_default", nullable = false)
    @Builder.Default
    private boolean madeForKidsDefault = true;

    @Column(name = "category_id", nullable = false, length = 20)
    @Builder.Default
    private String categoryId = "1"; // Film & Animation

    @Column(name = "timezone", nullable = false, length = 50)
    @Builder.Default
    private String timezone = "Asia/Tashkent";

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "verified_for_custom_thumbnails", nullable = false)
    @Builder.Default
    private boolean verifiedForCustomThumbnails = false;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "tags_default", nullable = false, columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> tagsDefault = new ArrayList<>();

    @Column(name = "description_footer", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String descriptionFooter = "";

    @OneToMany(mappedBy = "channel", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Playlist> playlists = new ArrayList<>();

    @OneToMany(mappedBy = "channel", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<PublishSlot> publishSlots = new ArrayList<>();
}
