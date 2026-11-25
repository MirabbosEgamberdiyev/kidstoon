package uz.kidstoon.render.ffmpeg;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class ProcessExecutor {

    public String execute(List<String> command, Duration timeout) {
        log.info("Executing process: {}", String.join(" ", command));

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);

        List<String> outputLines = new ArrayList<>();

        try {
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    outputLines.add(line);
                }
            }

            boolean finished = process.waitFor(timeout.toSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                log.error("Process timed out after {} seconds: {}", timeout.toSeconds(), command.get(0));
                throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT, "Process timed out: " + command.get(0));
            }

            int exitCode = process.exitValue();
            String combinedOutput = String.join("\n", outputLines);

            if (exitCode != 0) {
                log.error("Process {} failed with exit code {}:\n{}", command.get(0), exitCode, combinedOutput);
                throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED,
                        String.format("Process '%s' exited with code %d: %s", command.get(0), exitCode, getRecentOutput(outputLines, 5)));
            }

            return combinedOutput;

        } catch (KidsToonException e) {
            throw e;
        } catch (Exception e) {
            log.error("Execution exception while running {}", command.get(0), e);
            throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED, "Process execution error: " + e.getMessage(), e);
        }
    }

    private String getRecentOutput(List<String> lines, int count) {
        if (lines == null || lines.isEmpty()) return "";
        int from = Math.max(0, lines.size() - count);
        return String.join(" | ", lines.subList(from, lines.size()));
    }
}
