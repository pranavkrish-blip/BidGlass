package com.bidglass.lab;

import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Benchmarks unbuffered FileInputStream vs BufferedInputStream with 1 KB, 8 KB, and 64 KB buffers.
 * // CONCEPT [P4: BufferedInputStream vs FileInputStream] — contrasts syscalls of byte-by-byte I/O vs buffered streams
 */
@Component
public class IoLab {

    public LabResult run(int requestedBytes) throws IOException {
        // Cap at 512 KB so unbuffered byte-by-byte read completes quickly over HTTP
        int targetBytes = Math.max(32_768, Math.min(524_288, requestedBytes));
        int runs = 5;
        int warmup = 1;

        Path tempFile = Files.createTempFile("bidglass-iolab-", ".csv");
        try {
            writeSampleCsv(tempFile, targetBytes);
            File file = tempFile.toFile();

            LabRow unbuffered = LabModels.measure("FileInputStream (unbuffered byte)", warmup, runs, () -> {
                long sum = 0;
                try (FileInputStream fis = new FileInputStream(file)) {
                    int b;
                    while ((b = fis.read()) != -1) {
                        sum += b;
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return "bytes=" + file.length() + ", checksum=" + sum;
            });

            LabRow buf1k = measureBuffered(file, 1024, "BufferedInputStream (1 KB)", warmup, runs);
            LabRow buf8k = measureBuffered(file, 8192, "BufferedInputStream (8 KB)", warmup, runs);
            LabRow buf64k = measureBuffered(file, 65536, "BufferedInputStream (64 KB)", warmup, runs);

            return new LabResult("io", targetBytes, runs, List.of(unbuffered, buf1k, buf8k, buf64k), JvmInfo.current());
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private LabRow measureBuffered(File file, int bufferSize, String label, int warmup, int runs) {
        return LabModels.measure(label, warmup, runs, () -> {
            long sum = 0;
            try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(file), bufferSize)) {
                int b;
                while ((b = bis.read()) != -1) {
                    sum += b;
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return "buffer=" + bufferSize + "B, checksum=" + sum;
        });
    }

    private void writeSampleCsv(Path path, int minBytes) throws IOException {
        String row = "12,45,15500.00,2026-11-26T10:15:30Z\n";
        byte[] bytes = row.getBytes(StandardCharsets.UTF_8);
        try (BufferedOutputStream bos = new BufferedOutputStream(Files.newOutputStream(path), 65536)) {
            int written = 0;
            while (written < minBytes) {
                bos.write(bytes);
                written += bytes.length;
            }
        }
    }
}
