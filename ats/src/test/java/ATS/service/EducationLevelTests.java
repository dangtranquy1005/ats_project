package ATS.service;

import ATS.enums.EducationLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests cho {@link EducationLevel}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class EducationLevelTests {

    @ParameterizedTest(name = "[{index}] \"{0}\" -> {1}")
    @CsvSource({
            "'Đại học', UNIVERSITY",
            "'dai hoc', UNIVERSITY",
            "'Cử nhân', UNIVERSITY",
            "'Ky su', UNIVERSITY",
            "'Bachelor of Science', UNIVERSITY",
            "'B.Sc.', UNIVERSITY",
            "'B.Eng.', UNIVERSITY",
            "'Engineer', UNIVERSITY",
            "'UNIVERSITY', UNIVERSITY",
            "'Associate Degree', COLLEGE",
            "'Thạc sĩ', MASTER",
            "'M.Sc.', MASTER",
            "'Ph.D.', DOCTORATE",
            "'Tien si', DOCTORATE"
    })
    void parse_VietnameseEnglishOrAbbreviation_MapsToSameLevel(String value, EducationLevel expected) {
        // Arrange
        String requirement = value;

        // Act
        EducationLevel actual = EducationLevel.parse(requirement).orElseThrow();

        // Assert
        assertEquals(expected, actual);
    }

    @Test
    void parse_UnrecognizedRequirement_ReturnsEmpty() {
        // Arrange
        String requirement = "Chứng chỉ nghề ngắn hạn";

        // Act
        var actual = EducationLevel.parse(requirement);

        // Assert
        assertTrue(actual.isEmpty());
    }

    @ParameterizedTest(name = "[{index}] level={0}")
    @EnumSource(value = EducationLevel.class, names = {"MASTER", "UNIVERSITY"})
    void meets_HigherOrEqualCompletedLevel_ReturnsTrue(EducationLevel completed) {
        // Arrange
        EducationLevel required = levelBelow(completed);

        // Act
        boolean actual = completed.meets(required);

        // Assert
        assertTrue(actual);
    }

    @Test
    void meets_LowerCompletedLevel_ReturnsFalse() {
        // Arrange
        EducationLevel completed = EducationLevel.COLLEGE;
        EducationLevel required = EducationLevel.UNIVERSITY;

        // Act
        boolean actual = completed.meets(required);

        // Assert
        assertFalse(actual);
    }

    @Test
    void meets_HigherRequirement_ReturnsFalse() {
        // Arrange
        EducationLevel completed = EducationLevel.MASTER;
        EducationLevel required = EducationLevel.DOCTORATE;

        // Act
        boolean actual = completed.meets(required);

        // Assert
        assertFalse(actual);
    }

    @Test
    void canonicalRequirement_NullValue_ReturnsNone() {
        // Arrange
        String requirement = null;

        // Act
        String actual = EducationLevel.canonicalRequirement(requirement);

        // Assert
        assertEquals("NONE", actual);
    }

    @Test
    void canonicalRequirement_NoRequirementText_ReturnsNone() {
        // Arrange
        String requirement = "Không yêu cầu";

        // Act
        String actual = EducationLevel.canonicalRequirement(requirement);

        // Assert
        assertEquals("NONE", actual);
    }

    @Test
    void canonicalRequirement_UnparsableRequirement_ReturnsOriginalText() {
        // Arrange
        String requirement = "Công nghệ thông tin";

        // Act
        String actual = EducationLevel.canonicalRequirement(requirement);

        // Assert
        assertEquals("Công nghệ thông tin", actual);
    }

    @Test
    void unfinished_InProgressEducation_ReturnsTrue() {
        // Arrange
        String bachelorLine = "Bachelor degree - expected 2028";
        String masterLine = "Đang học thạc sĩ";

        // Act
        boolean bachelorInProgress = EducationLevel.unfinished(bachelorLine);
        boolean masterInProgress = EducationLevel.unfinished(masterLine);

        // Assert
        assertTrue(bachelorInProgress);
        assertTrue(masterInProgress);
    }

    @Test
    void unfinished_GraduatedEducation_ReturnsFalse() {
        // Arrange
        String educationLine = "Bachelor - Graduated 2021";

        // Act
        boolean actual = EducationLevel.unfinished(educationLine);

        // Assert
        assertFalse(actual);
    }

    private static EducationLevel levelBelow(EducationLevel level) {
        return level == EducationLevel.MASTER ? EducationLevel.UNIVERSITY : EducationLevel.COLLEGE;
    }

    @Test
    void fromCvEducation_missingDegree_fallsBackToSchoolKeywordsInEitherLanguage() {
        // Arrange
        List<String> universitySchools = List.of(
                "Đại học Bách khoa", "DAI HOC Bach Khoa", "Example UNIVERSITY", "Example College");
        List<String> collegeSchools = List.of("CAO ĐẲNG Kỹ thuật", "cao dang ky thuat");

        // Act
        List<EducationLevel> fromInstitution = universitySchools.stream()
                .map(school -> EducationLevel.fromCvEducation(null, school, null)).toList();
        List<EducationLevel> fromSourceText = universitySchools.stream()
                .map(school -> EducationLevel.fromCvEducation("", null, school)).toList();
        List<EducationLevel> fromCollege = collegeSchools.stream()
                .map(school -> EducationLevel.fromCvEducation(null, school, school)).toList();

        // Assert
        assertEquals(List.of(EducationLevel.UNIVERSITY, EducationLevel.UNIVERSITY,
                EducationLevel.UNIVERSITY, EducationLevel.UNIVERSITY), fromInstitution);
        assertEquals(List.of(EducationLevel.UNIVERSITY, EducationLevel.UNIVERSITY,
                EducationLevel.UNIVERSITY, EducationLevel.UNIVERSITY), fromSourceText);
        assertEquals(List.of(EducationLevel.COLLEGE, EducationLevel.COLLEGE), fromCollege);
    }

    @Test
    void fromCvEducation_noUsableEducationText_returnsNone() {
        // Arrange
        String institution = "UniversityX";
        String sourceText = "collegemate";

        // Act
        EducationLevel empty = EducationLevel.fromCvEducation(null, null, null);
        EducationLevel partialKeyword = EducationLevel.fromCvEducation(null, institution, sourceText);

        // Assert
        assertEquals(EducationLevel.NONE, empty);
        assertEquals(EducationLevel.NONE, partialKeyword);
    }

    @Test
    void fromCvEducation_explicitDegreeOrUnfinishedStatus_takesPriorityOverSchoolKeywords() {
        // Arrange
        String institution = "Example University";
        List<String> unfinishedSources = List.of("Đang học tại Đại học X", "chua tot nghiep dai hoc X",
                "Example University - expected 2028", "Pursuing Bachelor at Example College");

        // Act
        EducationLevel associate = EducationLevel.fromCvEducation("Associate", institution, null);
        EducationLevel bachelor = EducationLevel.fromCvEducation("Bachelor", "Example College", null);
        EducationLevel master = EducationLevel.fromCvEducation("Master", institution, null);
        EducationLevel college = EducationLevel.fromCvEducation("College", "Example College", null);
        EducationLevel associateAtCollege = EducationLevel.fromCvEducation("Associate", "Example College", null);
        EducationLevel mixed = EducationLevel.fromCvEducation("College - Associate degree", "Example College", null);
        List<EducationLevel> unfinished = unfinishedSources.stream()
                .map(source -> EducationLevel.fromCvEducation(null, institution, source)).toList();

        // Assert
        assertEquals(EducationLevel.COLLEGE, associate);
        assertEquals(EducationLevel.UNIVERSITY, bachelor);
        assertEquals(EducationLevel.MASTER, master);
        assertEquals(EducationLevel.UNIVERSITY, college);
        assertEquals(EducationLevel.COLLEGE, associateAtCollege);
        assertEquals(EducationLevel.COLLEGE, mixed);
        assertEquals(List.of(EducationLevel.NONE, EducationLevel.NONE,
                EducationLevel.NONE, EducationLevel.NONE), unfinished);
    }

    @Test
    void fromCvEducation_allowingStudy_acceptsLevelWithoutChangingDefaultPolicy() {
        // Arrange
        String institution = "Hanoi University of Civil Engineering";
        String sourceText = "Hanoi University of Civil Engineering | Information Technology | Expected graduation: 2027";

        // Act
        EducationLevel defaultPolicy = EducationLevel.fromCvEducation(null, institution, sourceText);
        EducationLevel allowed = EducationLevel.fromCvEducation(null, institution, sourceText, true);
        EducationLevel allowedExplicit = EducationLevel.fromCvEducation("University", null, sourceText, true);
        EducationLevel inProgressMaster = EducationLevel.fromCvEducation("Đang học Thạc sĩ", null, null, true);
        EducationLevel inProgressCollege = EducationLevel.fromCvEducation("Đang học Cao đẳng", null, null, true);

        // Assert
        assertEquals(EducationLevel.NONE, defaultPolicy);
        assertEquals(EducationLevel.UNIVERSITY, allowed);
        assertEquals(EducationLevel.UNIVERSITY, allowedExplicit);
        assertEquals(EducationLevel.MASTER, inProgressMaster);
        assertFalse(inProgressCollege.meets(EducationLevel.UNIVERSITY));
    }
}
