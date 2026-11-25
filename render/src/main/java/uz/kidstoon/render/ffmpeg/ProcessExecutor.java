package uz.kidstoon.render.ffmpeg;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Slf4j
@Component
public class ProcessExecutor {

    private static final int TAIL_LINE_LIMIT = 50;

    public String execute(List<String> command, Duration timeout) {
        log.info("Executing process: {}", String.join(" ", command));

        Path outputLog = null;
        Process process = null;
        try {
            outputLog = Files.createTempFile("kidstoon_proc_", ".log");
            ProcessBuilder pb = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(outputLog.toFile());

            process = pb.start();
            long timeoutMs = timeout != null ? Math.max(100L, timeout.toMillis()) : 60_000L;
            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);

            if (!finished) {
                terminateProcessTree(process);
                String tail = readTailLines(outputLog, TAIL_LINE_LIMIT);
                log.error("Process timed out after {}ms: {} (tail: {})", timeoutMs, command.get(0), tail);
                throw new KidsToonException(
                        ErrorCode.NETWORK_TIMEOUT,
                        "Process timed out after " + timeoutMs + "ms: " + command.get(0)
                );
            }

            int exitCode = process.exitValue();
            String tailOutput = readTailLines(outputLog, TAIL_LINE_LIMIT);

            if (exitCode != 0) {
                log.error("Process {} failed with exit code {}:\n{}", command.get(0), exitCode, tailOutput);
                throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED,
                        String.format("Process '%s' exited with code %d: %s", command.get(0), exitCode, tailOutput));
            }

            return tailOutput;

        } catch (KidsToonException e) {
            throw e;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            if (process != null) {
                terminateProcessTree(process);
            }
            throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED, "Process interrupted: " + command.get(0), ie);
        } catch (Exception e) {
            log.error("Execution exception while running {}", command.get(0), e);
            throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED, "Process execution error: " + e.getMessage(), e);
        } finally {
            if (outputLog != null) {
                try {
                    Files.deleteIfExists(outputLog);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void terminateProcessTree(Process process) {
        try {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
        } catch (Exception ignored) {
        }
        try {
            process.destroyForcibly();
            process.waitFor(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
    }

    private String readTailLines(Path logFile, int limit) {
        if (logFile == null || !Files.exists(logFile)) {
            return "";
        }
        Deque<String> deque = new ArrayDeque<>(limit);
        try (Stream<String> lines = Files.lines(logFile, StandardCharsets.UTF_8)) {
            lines.forEach(line -> {
                if (deque.size() >= limit) {
                    deque.removeFirst();
                }
                deque.addLast(line);
            });
        } catch (IOException e) {
            return "";
        }
        return String.join("\n", new ArrayList<>(deque));
    }
}
