package ATS.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests cho {@link PdfTextExtractor}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class PdfTextExtractorTests {

    private static byte[] fourPagePdf() throws IOException {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 1; i <= 4; i++) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(40, 700);
                    content.showText("Page " + i + " Java developer experience and education.");
                    if (i == 4) {
                        content.showText(" FourthPageSkill Kubernetes");
                    }
                    content.endText();
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void extractText_PdfWithFourPages_ExtractsTextFromFourthPage() throws IOException {
        // Arrange
        byte[] pdf = fourPagePdf();
        PdfTextExtractor extractor = new PdfTextExtractor(false);

        // Act
        String text = extractor.extractText(new ByteArrayInputStream(pdf));

        // Assert
        assertTrue(text.contains("FourthPageSkill"));
    }

    @Test
    void extractText_MalformedPdfBytes_ThrowsPdfExtractionException() {
        // Arrange
        PdfTextExtractor extractor = new PdfTextExtractor(false);
        byte[] malformed = new byte[]{1, 2, 3};

        // Act
        PdfTextExtractor.PdfExtractionException error = assertThrows(PdfTextExtractor.PdfExtractionException.class,
                () -> extractor.extractText(new ByteArrayInputStream(malformed)));

        // Assert
        assertNotNull(error.getMessage());
        assertFalse(error.getMessage().isBlank());
    }
}
