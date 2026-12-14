package dev.serazon.audioanalyser.audio;

import dev.serazon.audioanalyser.model.AudioData;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Decodes WAV and MP3 files via Java Sound SPI (including mp3spi + jlayer) into
 * unified 16-bit signed little-endian PCM in memory.
 */
public final class AudioDecoder {

    private AudioDecoder() {
    }

    public static AudioData decode(File file) throws IOException, UnsupportedAudioFileException {
        if (file == null || !file.isFile()) {
            throw new IOException("音频文件不存在");
        }

        try (AudioInputStream rawStream = AudioSystem.getAudioInputStream(file)) {
            AudioFormat base = rawStream.getFormat();
            float sampleRate = base.getSampleRate();
            if (sampleRate <= 0 || sampleRate == AudioSystem.NOT_SPECIFIED) {
                sampleRate = 44100.0f;
            }
            int rawChannels = base.getChannels();
            if (rawChannels <= 0 || rawChannels == AudioSystem.NOT_SPECIFIED) {
                rawChannels = 2;
            }

            AudioFormat targetFormat = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    sampleRate,
                    16,
                    rawChannels,
                    rawChannels * 2,
                    sampleRate,
                    false
            );

            byte[] pcmBytes;
            if (matchesTargetPcm16(base)) {
                pcmBytes = readAllBytes(rawStream);
            } else if (AudioSystem.isConversionSupported(targetFormat, base)) {
                try (AudioInputStream decodedStream = AudioSystem.getAudioInputStream(targetFormat, rawStream)) {
                    pcmBytes = readAllBytes(decodedStream);
                }
            } else if (base.getEncoding() == AudioFormat.Encoding.PCM_FLOAT && base.getSampleSizeInBits() == 32) {
                byte[] rawBytes = readAllBytes(rawStream);
                pcmBytes = convertFloat32ToPcm16(rawBytes, base.isBigEndian());
            } else {
                // Let AudioSystem attempt conversion even when isConversionSupported reports conservatively.
                try (AudioInputStream decodedStream = AudioSystem.getAudioInputStream(targetFormat, rawStream)) {
                    pcmBytes = readAllBytes(decodedStream);
                }
            }

            int frameByteWidth = rawChannels * 2;
            int validLength = pcmBytes.length - (pcmBytes.length % frameByteWidth);
            if (validLength <= 0) {
                throw new IOException("音频文件不包含有效 PCM 采样数据");
            }

            short[] rawSamples = bytesToShortsLittleEndian(pcmBytes, validLength);
            int targetChannels = rawChannels > 2 ? 2 : rawChannels;
            short[] finalSamples = rawChannels > 2 ? downmixToStereo(rawSamples, rawChannels) : rawSamples;

            return new AudioData(
                    file.getName(),
                    file.getAbsolutePath(),
                    sampleRate,
                    targetChannels,
                    finalSamples
            );
        }
    }

    private static boolean matchesTargetPcm16(AudioFormat fmt) {
        return fmt.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                && fmt.getSampleSizeInBits() == 16
                && !fmt.isBigEndian()
                && fmt.getSampleRate() > 0;
    }

    private static byte[] readAllBytes(AudioInputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(65536);
        byte[] buffer = new byte[16384];
        int read;
        while ((read = stream.read(buffer)) != -1) {
            if (read > 0) {
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }

    private static short[] bytesToShortsLittleEndian(byte[] bytes, int length) {
        int sampleCount = length / 2;
        short[] samples = new short[sampleCount];
        for (int i = 0; i < sampleCount; i++) {
            int lo = bytes[i * 2] & 0xFF;
            int hi = bytes[i * 2 + 1];
            samples[i] = (short) ((hi << 8) | lo);
        }
        return samples;
    }

    private static byte[] convertFloat32ToPcm16(byte[] rawBytes, boolean bigEndian) {
        int sampleCount = rawBytes.length / 4;
        byte[] out = new byte[sampleCount * 2];
        for (int i = 0; i < sampleCount; i++) {
            int b0 = rawBytes[i * 4] & 0xFF;
            int b1 = rawBytes[i * 4 + 1] & 0xFF;
            int b2 = rawBytes[i * 4 + 2] & 0xFF;
            int b3 = rawBytes[i * 4 + 3] & 0xFF;
            int bits = bigEndian
                    ? (b0 << 24) | (b1 << 16) | (b2 << 8) | b3
                    : (b3 << 24) | (b2 << 16) | (b1 << 8) | b0;
            float v = Math.max(-1.0f, Math.min(1.0f, Float.intBitsToFloat(bits)));
            short s = (short) Math.round(v * 32767.0f);
            out[i * 2] = (byte) (s & 0xFF);
            out[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return out;
    }

    private static short[] downmixToStereo(short[] input, int rawChannels) {
        int frames = input.length / rawChannels;
        short[] stereo = new short[frames * 2];
        for (int f = 0; f < frames; f++) {
            int base = f * rawChannels;
            int left = input[base];
            int right = input[base + 1];
            if (rawChannels >= 3) {
                int center = input[base + 2];
                left = clampShort(left + center / 2);
                right = clampShort(right + center / 2);
            }
            stereo[f * 2] = (short) left;
            stereo[f * 2 + 1] = (short) right;
        }
        return stereo;
    }

    private static int clampShort(int val) {
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, val));
    }
}
