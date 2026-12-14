package ATS.service.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextSimilarityTests {
    @Test
    void emptyAndNullInputsReturnZero() {
        assertEquals(0.0, TextSimilarity.cosine(null, "Java"), 1e-12);
        assertEquals(0.0, TextSimilarity.cosine("Java", ""), 1e-12);
        assertEquals(0.0, TextSimilarity.cosine("   ", "..."), 1e-12);
    }

    @Test
    void identicalAndTechnicalTokensMatchAccurately() {
        assertEquals(1.0, TextSimilarity.cosine("C++ C# .NET", "C++ C# .NET"), 1e-12);
        double partial = TextSimilarity.cosine("Java Spring Boot PostgreSQL", "Java Spring Boot Docker");
        assertTrue(partial > 0.3 && partial < 1.0);
        assertEquals(0.0, TextSimilarity.cosine("Python FastAPI", "Java Spring"), 1e-12);
    }

    @Test
    void unicodeNormalizationMatchesNfkcForms() {
        assertEquals(1.0, TextSimilarity.cosine("Ｊａｖａ Phát triển", "java phát triển"), 1e-12);
    }
}
