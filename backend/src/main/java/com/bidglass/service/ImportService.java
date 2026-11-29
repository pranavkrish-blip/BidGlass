package com.bidglass.service;

import com.bidglass.domain.Auction;
import com.bidglass.domain.EnglishAuction;
import com.bidglass.domain.SealedBidAuction;
import com.bidglass.domain.enums.AuctionStatus;
import com.bidglass.domain.enums.AuctionType;
import com.bidglass.exception.InvalidImportDataException;
import com.bidglass.repository.AuctionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Imports auction items from CSV using BufferedInputStream and exports auctions via StringBuilder.
 * // CONCEPT [P4: BufferedInputStream vs FileInputStream] — buffers raw InputStream bytes before decoding lines
 * // CONCEPT [P3: try/catch/finally, throw vs throws] — finally block explicitly closes stream
 * // CONCEPT [P3: StringBuilder] — builds CSV export output efficiently
 */
@Service
public class ImportService {

    private final AuctionRepository auctionRepository;

    public ImportService(AuctionRepository auctionRepository) {
        this.auctionRepository = auctionRepository;
    }

    @Transactional
    public List<Auction> importCsv(InputStream rawStream, Long createdById) throws IOException {
        BufferedInputStream bis = null;
        List<Auction> toSave = new ArrayList<>();
        Instant now = Instant.now();

        // CONCEPT [P3: try/catch/finally, throw vs throws] — explicit try/finally closes BufferedInputStream
        try {
            // CONCEPT [P4: BufferedInputStream vs FileInputStream] — wrap raw stream with 8 KB buffer
            bis = new BufferedInputStream(rawStream, 8192);
            BufferedReader reader = new BufferedReader(new InputStreamReader(bis, StandardCharsets.UTF_8));

            String header = reader.readLine();
            if (header == null || header.isBlank()) {
                throw new InvalidImportDataException("CSV file is empty.", 1);
            }

            String line;
            int lineNum = 1;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                if (line.isBlank() || line.trim().startsWith("#")) {
                    continue;
                }
                Auction parsed = parseRow(line, lineNum, now, createdById);
                toSave.add(parsed);
            }
        } finally {
            if (bis != null) {
                try {
                    bis.close();
                } catch (IOException ignored) {
                    // stream already closing
                }
            }
        }

        return auctionRepository.saveAll(toSave);
    }

    private Auction parseRow(String line, int lineNum, Instant now, Long createdById) {
        List<String> cols = splitCsvLine(line);
        if (cols.size() < 9) {
            throw new InvalidImportDataException("Expected 9 columns (title,category,type,startPrice,minIncrement,startsInMinutes,endsInMinutes,imageUrl,description).", lineNum);
        }

        String title = cols.get(0).trim();
        String category = cols.get(1).trim();
        String typeStr = cols.get(2).trim().toUpperCase();
        String startPriceStr = cols.get(3).trim();
        String minIncStr = cols.get(4).trim();
        String startsInStr = cols.get(5).trim();
        String endsInStr = cols.get(6).trim();
        String imageUrl = cols.get(7).trim();
        String description = cols.get(8).trim();

        if (title.isEmpty() || category.isEmpty()) {
            throw new InvalidImportDataException("Title and category cannot be blank.", lineNum);
        }

        AuctionType type;
        try {
            type = AuctionType.valueOf(typeStr);
        } catch (IllegalArgumentException ex) {
            throw new InvalidImportDataException("Unknown auction type '" + typeStr + "'. Must be ENGLISH or SEALED_BID.", lineNum);
        }

        BigDecimal startPrice;
        BigDecimal minInc;
        long startsInMin;
        long endsInMin;
        try {
            startPrice = new BigDecimal(startPriceStr);
            minInc = new BigDecimal(minIncStr);
            startsInMin = Long.parseLong(startsInStr);
            endsInMin = Long.parseLong(endsInStr);
        } catch (NumberFormatException ex) {
            throw new InvalidImportDataException("Invalid numeric value in price or minute offsets.", lineNum);
        }

        if (startPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidImportDataException("Start price must be greater than 0 (found " + startPrice + ").", lineNum);
        }
        if (minInc.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidImportDataException("Minimum increment must be greater than 0.", lineNum);
        }
        if (endsInMin <= startsInMin) {
            throw new InvalidImportDataException("End time must be after start time.", lineNum);
        }

        Auction auction = (type == AuctionType.SEALED_BID) ? new SealedBidAuction() : new EnglishAuction();
        auction.setTitle(title);
        auction.setCategory(category);
        auction.setStartPrice(startPrice);
        auction.setCurrentPrice(startPrice);
        auction.setMinIncrement(minInc);
        auction.setStartTime(now.plus(startsInMin, ChronoUnit.MINUTES));
        auction.setEndTime(now.plus(endsInMin, ChronoUnit.MINUTES));
        auction.setImageUrl(imageUrl.isEmpty() ? null : imageUrl);
        auction.setDescription(description);
        auction.setCreatedById(createdById);
        auction.setStatus(startsInMin <= 0 ? AuctionStatus.LIVE : AuctionStatus.SCHEDULED);
        return auction;
    }

    /**
     * Export all auctions to CSV format using StringBuilder.
     * // CONCEPT [P3: StringBuilder] — avoids O(n^2) string concatenation when building CSV rows
     */
    public String exportCsv(List<Auction> auctions) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("id,title,category,type,status,startPrice,currentPrice,endTime\n");
        for (Auction a : auctions) {
            String type = (a instanceof EnglishAuction) ? "ENGLISH" : "SEALED_BID";
            sb.append(a.getId()).append(',')
              .append(escapeCsv(a.getTitle())).append(',')
              .append(escapeCsv(a.getCategory())).append(',')
              .append(type).append(',')
              .append(a.getStatus()).append(',')
              .append(a.getStartPrice().toPlainString()).append(',')
              .append(a.getCurrentPrice().toPlainString()).append(',')
              .append(a.getEndTime()).append('\n');
        }
        return sb.toString();
    }

    private String escapeCsv(String val) {
        if (val == null) return "";
        if (val.contains(",") || val.contains("\"") || val.contains("\n")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }

    private List<String> splitCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                result.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        result.add(current.toString());
        return result;
    }
}
