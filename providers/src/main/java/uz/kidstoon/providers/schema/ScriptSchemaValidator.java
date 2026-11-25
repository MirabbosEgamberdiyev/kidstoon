package uz.kidstoon.providers.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScriptSchemaValidator {

    private final ObjectMapper objectMapper;
    private JsonSchema jsonSchema;

    @PostConstruct
    public void init() {
        try {
            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
            ClassPathResource resource = new ClassPathResource("schemas/script.v1.json");
            try (InputStream inputStream = resource.getInputStream()) {
                this.jsonSchema = factory.getSchema(inputStream);
            }
            log.info("Initialized Script JSON Schema validator successfully");
        } catch (Exception e) {
            log.error("Failed to load script.v1.json schema", e);
            throw new IllegalStateException("Failed to load script.v1.json schema", e);
        }
    }

    public List<String> validate(String jsonPayload, int expectedDurationSec) {
        List<String> errors = new ArrayList<>();
        try {
            JsonNode rootNode = objectMapper.readTree(jsonPayload);

            // 1. JSON Schema structural validation
            Set<ValidationMessage> schemaViolations = jsonSchema.validate(rootNode);
            for (ValidationMessage vm : schemaViolations) {
                errors.add("Schema violation: " + vm.getMessage());
            }

            // 2. Business logic validation
            validateBusinessRules(rootNode, expectedDurationSec, errors);

        } catch (Exception e) {
            errors.add("Malformed JSON: " + e.getMessage());
        }
        return errors;
    }

    public void validateOrThrow(String jsonPayload, int expectedDurationSec) {
        List<String> errors = validate(jsonPayload, expectedDurationSec);
        if (!errors.isEmpty()) {
            String combined = String.join("; ", errors);
            log.warn("Script validation failed: {}", combined);
            throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, combined);
        }
    }

    private void validateBusinessRules(JsonNode rootNode, int expectedDurationSec, List<String> errors) {
        JsonNode scenesNode = rootNode.path("scenes");
        if (scenesNode.isArray() && !scenesNode.isEmpty()) {
            double lastEnd = 0.0;
            for (int i = 0; i < scenesNode.size(); i++) {
                JsonNode scene = scenesNode.get(i);
                double start = scene.path("startSec").asDouble(-1.0);
                double end = scene.path("endSec").asDouble(-1.0);

                if (start < 0 || end <= start) {
                    errors.add(String.format("Scene %d timing invalid: startSec=%.1f, endSec=%.1f", i + 1, start, end));
                }

                // Check contiguous timeline
                if (i > 0 && Math.abs(start - lastEnd) > 0.5) {
                    errors.add(String.format("Scene %d does not connect smoothly with Scene %d (gap or overlap: %.1f vs %.1f)",
                            i + 1, i, start, lastEnd));
                }
                lastEnd = end;
            }

            // Check total duration tolerance (+/- 15%)
            if (expectedDurationSec > 0) {
                double minDuration = expectedDurationSec * 0.85;
                double maxDuration = expectedDurationSec * 1.15;
                if (lastEnd < minDuration || lastEnd > maxDuration) {
                    errors.add(String.format("Script total duration %.1fs is outside expected range [%.1fs - %.1fs]",
                            lastEnd, minDuration, maxDuration));
                }
            }
        }

        // Verify characters consistency
        JsonNode charsNode = rootNode.path("characters");
        Set<String> declaredCharacters = new HashSet<>();
        if (charsNode.isArray()) {
            for (JsonNode c : charsNode) {
                declaredCharacters.add(c.path("name").asText().toLowerCase());
            }
        }

        if (scenesNode.isArray()) {
            for (int i = 0; i < scenesNode.size(); i++) {
                JsonNode sceneChars = scenesNode.get(i).path("characters");
                if (sceneChars.isArray()) {
                    for (JsonNode sc : sceneChars) {
                        String name = sc.asText().toLowerCase();
                        if (!declaredCharacters.contains(name)) {
                            errors.add(String.format("Scene %d references undeclared character '%s'", i + 1, sc.asText()));
                        }
                    }
                }
            }
        }
    }
}
