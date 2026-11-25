package uz.kidstoon.providers.image;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

@Slf4j
@Service("mockImageProvider")
@Profile({"local", "test"})
public class MockImageProvider implements ImageProvider {

    @Override
    public String getProviderName() {
        return "MOCK_IMAGE";
    }

    @Override
    public ImageGenerationResult generateImage(ImagePromptRequest request) {
        int width = request.getWidth() > 0 ? request.getWidth() : 1920;
        int height = request.getHeight() > 0 ? request.getHeight() : 1080;
        log.info("MockImageProvider generating cartoon graphic {}x{} for seed {}", width, height, request.getSeed());

        byte[] pngBytes = renderMockCartoonFrame(width, height, request.getPromptEn(), request.getSeed());

        return ImageGenerationResult.builder()
                .imageBytes(pngBytes)
                .mimeType("image/png")
                .width(width)
                .height(height)
                .seed(request.getSeed())
                .costUsd(BigDecimal.ZERO)
                .providerTaskId("mock-img-task-" + System.currentTimeMillis())
                .build();
    }

    private byte[] renderMockCartoonFrame(int width, int height, String prompt, long seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();

        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // Sky gradient
            GradientPaint skyPaint = new GradientPaint(
                    0, 0, new Color(135, 206, 250), // Sky blue
                    0, height * 0.65f, new Color(240, 248, 255)
            );
            g.setPaint(skyPaint);
            g.fillRect(0, 0, width, (int) (height * 0.65));

            // Green hills
            GradientPaint hillPaint = new GradientPaint(
                    0, height * 0.65f, new Color(106, 190, 48),
                    0, height, new Color(46, 139, 87)
            );
            g.setPaint(hillPaint);
            g.fillOval(-100, (int) (height * 0.60), width + 200, (int) (height * 0.50));

            // Smiling Sun
            g.setColor(new Color(255, 223, 0));
            g.fillOval((int) (width * 0.82), (int) (height * 0.08), (int) (width * 0.12), (int) (width * 0.12));

            // Rainbow / Friendly banner
            g.setColor(new Color(255, 105, 180, 180));
            g.fillRoundRect((int) (width * 0.15), (int) (height * 0.35), (int) (width * 0.70), (int) (height * 0.20), 40, 40);

            // Friendly cartoon label
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, Math.max(28, width / 45)));
            String title = "KidsToon Studio — Scene Visual Master";
            FontMetrics fm = g.getFontMetrics();
            int titleX = (width - fm.stringWidth(title)) / 2;
            g.drawString(title, titleX, (int) (height * 0.44));

            // Prompt snippet
            g.setFont(new Font("SansSerif", Font.PLAIN, Math.max(16, width / 70)));
            String snippet = prompt != null && prompt.length() > 80 ? prompt.substring(0, 80) + "..." : prompt;
            if (snippet != null) {
                int snippetX = (width - g.getFontMetrics().stringWidth(snippet)) / 2;
                g.drawString(snippet, snippetX, (int) (height * 0.49));
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            log.error("Failed to render mock cartoon image", e);
            return new byte[0];
        } finally {
            g.dispose();
        }
    }
}
