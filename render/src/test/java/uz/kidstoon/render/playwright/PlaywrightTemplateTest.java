package uz.kidstoon.render.playwright;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class PlaywrightTemplateTest {

    @Test
    @DisplayName("Should verify 2D fallback scene HTML5 canvas template is valid and contains render(t) function")
    void shouldValidateSceneTemplateStructure() throws Exception {
        ClassPathResource resource = new ClassPathResource("templates/scene_2d_template.html");
        assertThat(resource.exists()).isTrue();

        String html;
        try (InputStream in = resource.getInputStream()) {
            html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(html).contains("<canvas id=\"stage\"");
        assertThat(html).contains("width=\"1920\"");
        assertThat(html).contains("height=\"1080\"");
        assertThat(html).contains("window.render = function(t)");
        assertThat(html).contains("window.render(0.0);");
    }
}
