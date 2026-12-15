package ATS.service;

import ATS.dto.RankingItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests cho {@link RankingCsv}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class RankingCsvTests {

    private RankingItem sampleRow(String candidateName) {
        RankingItem row = new RankingItem(1L, 2L, 0.75, 0.5, 1.0, 0.0,
                candidateName, "Nguyễn, An@example.invalid", 1);
        row.setPassedHardFilter(true);
        return row;
    }

    @Test
    void write_AnyExport_StartsWithUtf8Bom() {
        // Arrange
        List<RankingItem> rows = List.of(sampleRow("Nguyễn, An"));

        // Act
        String csv = RankingCsv.write(rows);

        // Assert
        assertTrue(csv.startsWith("\uFEFF"), "CSV phải bắt đầu bằng BOM để Excel nhận UTF-8");
    }

    @Test
    void write_CandidateNameStartingWithEquals_IsEscapedAsLiteralText() {
        // Arrange
        List<RankingItem> rows = List.of(sampleRow("=HYPERLINK(\"x\")"));

        // Act
        String csv = RankingCsv.write(rows);

        // Assert
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\""),
                "Công thức phải bị vô hiệu hóa bằng dấu nháy đơn và nhân đôi dấu ngoặc kép");
    }

    @Test
    void write_FormulaPrefixedByWhitespace_IsEscapedAsLiteralText() {
        // Arrange
        List<RankingItem> rows = List.of(sampleRow("  =1+1"));

        // Act
        String csv = RankingCsv.write(rows);

        // Assert
        assertTrue(csv.contains("\"'  =1+1\""));
    }

    @Test
    void write_FieldContainingComma_IsWrappedInQuotes() {
        // Arrange
        List<RankingItem> rows = List.of(sampleRow("Nguyễn, An"));

        // Act
        String csv = RankingCsv.write(rows);

        // Assert
        assertTrue(csv.contains("\"Nguyễn, An@example.invalid\""));
    }

    @Test
    void write_ScoreColumns_AreRenderedAsPercentWithOneDecimal() {
        // Arrange
        List<RankingItem> rows = List.of(sampleRow("Nguyễn, An"));

        // Act
        String csv = RankingCsv.write(rows);

        // Assert
        assertTrue(csv.endsWith("50.0,100.0,0.0,75.0\r\n"),
                "Thứ tự cột: kỹ năng, kinh nghiệm, học vấn, tổng điểm");
    }
}
