package uz.kidstoon.youtube.distribution;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.policy.ContentPolicyValidator;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class DistributionPlanner {

    private final DistributionTargetRepository targetRepository;
    private final YouTubeChannelRepository channelRepository;
    private final ScriptRepository scriptRepository;
    private final ContentPolicyValidator contentPolicyValidator;
    private final ObjectMapper objectMapper;

    @Autowired
    public DistributionPlanner(
            DistributionTargetRepository targetRepository,
            YouTubeChannelRepository channelRepository,
            ScriptRepository scriptRepository,
            ContentPolicyValidator contentPolicyValidator,
            ObjectMapper objectMapper
    ) {
        this.targetRepository = targetRepository;
        this.channelRepository = channelRepository;
        this.scriptRepository = scriptRepository;
        this.contentPolicyValidator = contentPolicyValidator;
        this.objectMapper = objectMapper;
    }

    public DistributionPlanner(
            DistributionTargetRepository targetRepository,
            YouTubeChannelRepository channelRepository,
            ScriptRepository scriptRepository,
            ObjectMapper objectMapper
    ) {
        this(targetRepository, channelRepository, scriptRepository, new ContentPolicyValidator(null), objectMapper);
    }

    /**
     * Builds and persists distribution_target rows for a video job based on requested channels, formats, and languages.
     */
    @Transactional
    public List<DistributionTarget> planDistribution(VideoJob job, List<YouTubeChannel> targetChannels) {
        log.info("Planning distribution targets for job: {}", job.getId());

        Script script = scriptRepository.findByJobId(job.getId()).stream().findFirst().orElse(null);
        if (script == null) {
            log.error("Cannot plan distribution: script not found for job {}", job.getId());
            return List.of();
        }

        List<YouTubeChannel> channels = targetChannels != null && !targetChannels.isEmpty()
                ? targetChannels
                : channelRepository.findByActiveTrue();

        List<String> formats = job.getRequestedFormats().isEmpty()
                ? List.of("16:9")
                : job.getRequestedFormats();

        List<DistributionTarget> createdTargets = new ArrayList<>();

        try {
            JsonNode scriptRoot = objectMapper.readTree(script.getJsonPayload());
            JsonNode ytNode = scriptRoot.path("youtube").path("perLanguage");

            for (YouTubeChannel channel : channels) {
                for (String formatLabel : formats) {
                    VideoFormat format = switch (formatLabel) {
                        case "9:16", "SHORTS_9_16" -> VideoFormat.SHORTS_9_16;
                        case "1:1", "SQUARE_1_1" -> VideoFormat.SQUARE_1_1;
                        default -> VideoFormat.LANDSCAPE_16_9;
                    };

                    String language = channel.getDefaultLanguage() != null ? channel.getDefaultLanguage() : "uz";
                    String idempotencyKey = HashUtils.computeInputHash(job.getId(), channel.getId(), format.name(), language);

                    // Check if already planned
                    if (targetRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
                        continue;
                    }

                    // Extract localized metadata
                    String title = formatTitle(scriptRoot, language, format);
                    String description = formatDescription(scriptRoot, language, channel.getDescriptionFooter());
                    List<String> tags = extractTags(scriptRoot, language, channel.getTagsDefault());

                    // Policy & Metadata Honesty check: verify no copyright/trademark or deceptive keywords
                    contentPolicyValidator.validateContent(title, "YouTube Title for channel " + channel.getTitle());
                    contentPolicyValidator.validateContent(String.join(" ", tags), "YouTube Tags for channel " + channel.getTitle());

                    DistributionTarget target = DistributionTarget.builder()
                            .tenant(job.getTenant())
                            .job(job)
                            .channel(channel)
                            .format(format)
                            .language(language)
                            .title(title)
                            .description(description)
                            .tags(tags)
                            .categoryId(channel.getCategoryId() != null ? channel.getCategoryId() : "1")
                            .privacyStatus(channel.getDefaultPrivacy())
                            .madeForKids(true)
                            .containsSyntheticMedia(true)
                            .status(DistributionStatus.PLANNED)
                            .idempotencyKey(idempotencyKey)
                            .build();

                    createdTargets.add(targetRepository.save(target));
                }
            }

            log.info("Generated {} distribution targets for job {}", createdTargets.size(), job.getId());
            return createdTargets;

        } catch (Exception e) {
            log.error("Failed to parse script for distribution planning", e);
            return List.of();
        }
    }

    private String formatTitle(JsonNode scriptRoot, String lang, VideoFormat format) {
        String baseTitle = uz.kidstoon.common.i18n.Messages.get(lang, "youtube.defaultTitle");
        JsonNode perLang = scriptRoot.path("youtube").path("perLanguage");
        if (perLang.isArray()) {
            for (JsonNode node : perLang) {
                if (lang.equalsIgnoreCase(node.path("languageCode").asText())) {
                    baseTitle = node.path("title").asText(baseTitle);
                    break;
                }
            }
        }
        if (format == VideoFormat.SHORTS_9_16 && !baseTitle.contains("#Shorts")) {
            baseTitle = (baseTitle + " #Shorts").trim();
        }
        return baseTitle.length() > 100 ? baseTitle.substring(0, 100) : baseTitle;
    }

    private String formatDescription(JsonNode scriptRoot, String lang, String footer) {
        StringBuilder desc = new StringBuilder();
        JsonNode perLang = scriptRoot.path("youtube").path("perLanguage");
        if (perLang.isArray()) {
            for (JsonNode node : perLang) {
                if (lang.equalsIgnoreCase(node.path("languageCode").asText())) {
                    desc.append(node.path("description").asText("")).append("\n\n");
                    break;
                }
            }
        }

        // Mandatory AI synthetic-media disclosure, in the video language
        desc.append(uz.kidstoon.common.i18n.Messages.get(lang, "youtube.aiDisclosure")).append("\n\n");

        if (footer != null && !footer.isBlank()) {
            desc.append(footer);
        }

        String result = desc.toString().trim();
        return result.length() > 5000 ? result.substring(0, 5000) : result;
    }

    private List<String> extractTags(JsonNode scriptRoot, String lang, List<String> channelDefaults) {
        List<String> tags = new ArrayList<>(channelDefaults != null ? channelDefaults : List.of());
        JsonNode perLang = scriptRoot.path("youtube").path("perLanguage");
        if (perLang.isArray()) {
            for (JsonNode node : perLang) {
                if (lang.equalsIgnoreCase(node.path("languageCode").asText())) {
                    JsonNode tagsNode = node.path("tags");
                    if (tagsNode.isArray()) {
                        for (JsonNode t : tagsNode) {
                            tags.add(t.asText());
                        }
                    }
                    break;
                }
            }
        }
        return tags;
    }
}
