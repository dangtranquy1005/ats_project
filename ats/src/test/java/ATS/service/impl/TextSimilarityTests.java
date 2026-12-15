package ATS.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests cho {@link TextSimilarity}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class TextSimilarityTests {

    @Test
    void cosine_NullJobText_ReturnsZero() {
        // Arrange
        String job = null;
        String experience = "Java";

        // Act
        double actual = TextSimilarity.cosine(job, experience);

        // Assert
        assertEquals(0.0, actual, 1e-12);
    }

    @ParameterizedTest(name = "[{index}] job=\"{0}\", experience=\"{1}\"")
    @CsvSource({
            "'Java', ''",
            "'', 'Java'",
            "'   ', '...'"
    })
    void cosine_BlankOrPunctuationOnlyText_ReturnsZero(String job, String experience) {
        // Arrange
        String jobText = job;
        String experienceText = experience;

        // Act
        double actual = TextSimilarity.cosine(jobText, experienceText);

        // Assert
        assertEquals(0.0, actual, 1e-12);
    }

    @Test
    void cosine_IdenticalTechnicalTokens_ReturnsOne() {
        // Arrange
        String text = "C++ C# .NET";

        // Act
        double actual = TextSimilarity.cosine(text, text);

        // Assert
        assertEquals(1.0, actual, 1e-12);
    }

    @Test
    void cosine_PartiallyOverlappingText_ReturnsFractionBetweenZeroAndOne() {
        // Arrange
        String job = "Java Spring Boot PostgreSQL";
        String experience = "Java Spring Boot Docker";

        // Act
        double actual = TextSimilarity.cosine(job, experience);

        // Assert
        assertTrue(actual > 0.3 && actual < 1.0, "Expected partial similarity, actual=" + actual);
    }

    @Test
    void cosine_DisjointVocabulary_ReturnsZero() {
        // Arrange
        String job = "Python FastAPI";
        String experience = "Java Spring";

        // Act
        double actual = TextSimilarity.cosine(job, experience);

        // Assert
        assertEquals(0.0, actual, 1e-12);
    }

    @Test
    void cosine_NfkcUnicodeVariants_ReturnsOne() {
        // Arrange
        String fullWidth = "Ｊａｖａ Phát triển";
        String normalized = "java phát triển";

        // Act
        double actual = TextSimilarity.cosine(fullWidth, normalized);

        // Assert
        assertEquals(1.0, actual, 1e-12);
    }
}
