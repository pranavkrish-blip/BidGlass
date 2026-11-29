package com.bidglass.lab;

import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.StringTokenizer;

/**
 * Benchmarks String concatenation vs StringBuilder and CSV tokenization variants.
 * // CONCEPT [P3: String vs StringBuilder performance] — measures loop concatenation vs StringBuilder + tokenizers
 */
@Component
public class StringLab {

    public LabResult run(int requestedN) {
        int n = Math.max(1000, Math.min(20_000, requestedN));
        int runs = 5;
        int warmup = 2;

        LabRow concatRow = LabModels.measure("String += in loop", warmup, runs, () -> {
            String out = "";
            for (int i = 0; i < n; i++) {
                out += "bid," + i + ",1500.00\n";
            }
            return "len=" + out.length();
        });

        LabRow sbRow = LabModels.measure("StringBuilder.append", warmup, runs, () -> {
            StringBuilder sb = new StringBuilder(n * 20);
            for (int i = 0; i < n; i++) {
                sb.append("bid,").append(i).append(",1500.00\n");
            }
            return "len=" + sb.length();
        });

        String sampleCsv = "Vintage Camera,Collectibles,ENGLISH,15000,500,-10,1440,https://picsum.photos/seed/cam/800/600,Classic rangefinder";
        int tokenIters = Math.min(50_000, n * 5);

        LabRow splitRow = LabModels.measure("String.split(',')", warmup, runs, () -> {
            int count = 0;
            for (int i = 0; i < tokenIters; i++) {
                count += sampleCsv.split(",").length;
            }
            return "tokens=" + count;
        });

        LabRow tokenizerRow = LabModels.measure("StringTokenizer", warmup, runs, () -> {
            int count = 0;
            for (int i = 0; i < tokenIters; i++) {
                StringTokenizer st = new StringTokenizer(sampleCsv, ",");
                while (st.hasMoreTokens()) {
                    st.nextToken();
                    count++;
                }
            }
            return "tokens=" + count;
        });

        LabRow manualScanRow = LabModels.measure("Manual char scan", warmup, runs, () -> {
            int count = 0;
            for (int i = 0; i < tokenIters; i++) {
                count += manualSplit(sampleCsv).size();
            }
            return "tokens=" + count;
        });

        return new LabResult(
                "strings",
                n,
                runs,
                List.of(concatRow, sbRow, splitRow, tokenizerRow, manualScanRow),
                JvmInfo.current()
        );
    }

    private List<String> manualSplit(String line) {
        List<String> out = new ArrayList<>(9);
        int start = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == ',') {
                out.add(line.substring(start, i));
                start = i + 1;
            }
        }
        out.add(line.substring(start));
        return out;
    }
}
