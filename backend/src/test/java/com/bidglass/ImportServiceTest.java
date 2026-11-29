package com.bidglass;

import com.bidglass.domain.Auction;
import com.bidglass.exception.InvalidImportDataException;
import com.bidglass.service.ImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ImportServiceTest {

    @Autowired
    private ImportService importService;

    @Test
    void validCsvImportsAllRows() throws Exception {
        String csv = """
                title,category,type,startPrice,minIncrement,startsInMinutes,endsInMinutes,imageUrl,description
                Sony Camera,Gadgets,ENGLISH,25000,500,-10,1440,https://picsum.photos/seed/cam/800/600,"Mirrorless camera, lightly used"
                Art Print,Art,SEALED_BID,5000,200,15,2880,https://picsum.photos/seed/art/800/600,Limited print
                """;
        List<Auction> imported = importService.importCsv(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), 1L);
        assertEquals(2, imported.size());
    }

    @Test
    void referenceValidCsvFixtureImportsAllRows() throws Exception {
        try (var input = Files.newInputStream(Path.of("..", "reference", "seed", "items-import-valid.csv"))) {
            List<Auction> imported = importService.importCsv(input, 1L);
            assertEquals(2, imported.size());
            assertEquals("Sony Camera", imported.get(0).getTitle());
            assertEquals("Art Print", imported.get(1).getTitle());
        }
    }

    @Test
    void invalidCsvReportsExactLineNumber() {
        String csv = """
                title,category,type,startPrice,minIncrement,startsInMinutes,endsInMinutes,imageUrl,description
                Valid Item,Gadgets,ENGLISH,1000,50,0,60,https://picsum.photos/seed/a/800/600,Good item
                Bad Price,Gadgets,ENGLISH,-500,50,0,60,https://picsum.photos/seed/b/800/600,Negative price
                """;
        InvalidImportDataException ex = assertThrows(InvalidImportDataException.class,
                () -> importService.importCsv(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), 1L));
        assertEquals(3, ex.getLineNumber());
    }

    @Test
    void unknownAuctionTypeReportsLineNumber() {
        String csv = """
                title,category,type,startPrice,minIncrement,startsInMinutes,endsInMinutes,imageUrl,description
                Bad Type,Art,DUTCH,1000,50,0,60,https://picsum.photos/seed/c/800/600,Invalid type
                """;
        InvalidImportDataException ex = assertThrows(InvalidImportDataException.class,
                () -> importService.importCsv(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), 1L));
        assertEquals(2, ex.getLineNumber());
    }
}
