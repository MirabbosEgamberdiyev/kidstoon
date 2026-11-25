package uz.kidstoon.providers.music;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

@Slf4j
@Service("mockMusicProvider")
@Profile({"local", "test"})
public class MockMusicProvider implements MusicProvider {

    @Override
    public String getProviderName() {
        return "MOCK_MUSIC";
    }

    @Override
    public MusicGenerationResult generateMusic(MusicPromptRequest request) {
        int durationSec = request.getTargetDurationSec() > 0 ? request.getTargetDurationSec() : 60;
        log.info("MockMusicProvider generating synthetic WAV song for duration: {}s", durationSec);

        byte[] wavBytes = generateSynthesizedWav(durationSec, request.getBpm());

        return MusicGenerationResult.builder()
                .audioBytes(wavBytes)
                .vocalStemBytes(wavBytes)
                .mimeType("audio/wav")
                .actualDurationMs(durationSec * 1000L)
                .costUsd(BigDecimal.ZERO)
                .providerTaskId("mock-music-task-" + System.currentTimeMillis())
                .build();
    }

    /**
     * Synthesizes valid 44.1kHz 16-bit mono PCM WAV audio file with playful musical arpeggios.
     */
    private byte[] generateSynthesizedWav(int durationSec, int bpm) {
        int sampleRate = 44100;
        int totalSamples = sampleRate * durationSec;
        short[] samples = new short[totalSamples];

        // Musical notes for C-Major pentatonic arpeggio (C4, E4, G4, A4)
        double[] frequencies = {261.63, 329.63, 392.00, 440.00};
        double noteDurationSamples = (60.0 / Math.max(bpm, 60)) * sampleRate / 2.0;

        for (int i = 0; i < totalSamples; i++) {
            int noteIndex = (int) (i / noteDurationSamples) % frequencies.length;
            double freq = frequencies[noteIndex];
            double envelope = Math.exp(-3.0 * ((i % (int) noteDurationSamples) / noteDurationSamples));
            double wave = Math.sin(2.0 * Math.PI * freq * i / sampleRate) * envelope;
            samples[i] = (short) (wave * 16000);
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             DataOutputStream out = new DataOutputStream(baos)) {

            int dataSize = totalSamples * 2;
            int chunkSize = 36 + dataSize;

            // RIFF header
            out.writeBytes("RIFF");
            out.writeInt(Integer.reverseBytes(chunkSize));
            out.writeBytes("WAVE");

            // fmt subchunk
            out.writeBytes("fmt ");
            out.writeInt(Integer.reverseBytes(16)); // SubChunk1Size for PCM
            out.writeShort(Short.reverseBytes((short) 1)); // AudioFormat (1 = PCM)
            out.writeShort(Short.reverseBytes((short) 1)); // NumChannels (1 = Mono)
            out.writeInt(Integer.reverseBytes(sampleRate)); // SampleRate
            out.writeInt(Integer.reverseBytes(sampleRate * 2)); // ByteRate (SampleRate * NumChannels * BitsPerSample/8)
            out.writeShort(Short.reverseBytes((short) 2)); // BlockAlign
            out.writeShort(Short.reverseBytes((short) 16)); // BitsPerSample

            // data subchunk
            out.writeBytes("data");
            out.writeInt(Integer.reverseBytes(dataSize));
            for (short sample : samples) {
                out.writeShort(Short.reverseBytes(sample));
            }

            return baos.toByteArray();
        } catch (IOException e) {
            log.error("Failed to synthesize mock WAV audio", e);
            return new byte[44]; // Fallback empty RIFF header
        }
    }
}
