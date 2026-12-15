package ATS.service;

import ATS.dto.AnalyzeResponse;
import ATS.entities.CVEducation;
import ATS.entities.CVExperience;
import ATS.entities.CVs;
import ATS.enums.DatePrecision;
import ATS.enums.MatchMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests cho {@link NlpResultMapper}. Mỗi test theo cấu trúc
 * Arrange - Act - Assert và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class NlpResultMapperTests {

    private final JsonMapper json = JsonMapper.builder().build();
    private final NlpResultMapper mapper = new NlpResultMapper();

    // ------------------------------------------------------------- toExperience

    @Test
    void toExperience_fullPayload_mapsEveryFieldAndLinksCv() {
        // Arrange
        AnalyzeResponse.Experience source = json.readValue("""
                {"companyName": "ABC", "jobTitle": "Developer",
                 "startDate": "2022-01-01", "endDate": "2023-06-01",
                 "startDatePrecision": "year", "endDatePrecision": "month",
                 "isCurrent": true, "description": "Java", "sourceText": "2022 - 06/2023"}
                """, AnalyzeResponse.Experience.class);
        CVs cv = new CVs();

        // Act
        CVExperience target = mapper.toExperience(source, cv);

        // Assert
        assertSame(cv, target.getCv());
        assertEquals("ABC", target.getCompanyName());
        assertEquals("Developer", target.getJobTitle());
        assertEquals(LocalDate.of(2022, 1, 1), target.getStartDate());
        assertEquals(LocalDate.of(2023, 6, 1), target.getEndDate());
        assertEquals(DatePrecision.YEAR, target.getStartDatePrecision());
        assertEquals(DatePrecision.MONTH, target.getEndDatePrecision());
        assertTrue(target.getCurrent());
        assertEquals("Java", target.getDescription());
        assertEquals("2022 - 06/2023", target.getSourceText());
    }

    @Test
    void toExperience_openEndedCurrentRole_leavesEndDateAndPrecisionNull() {
        // Arrange
        AnalyzeResponse.Experience source = json.readValue("""
                {"startDate": "2022-01-01", "endDate": null,
                 "startDatePrecision": "year", "endDatePrecision": null, "isCurrent": true}
                """, AnalyzeResponse.Experience.class);

        // Act
        CVExperience target = mapper.toExperience(source, new CVs());

        // Assert
        assertNull(target.getEndDate());
        assertNull(target.getEndDatePrecision());
        assertTrue(target.getCurrent());
    }

    @Test
    void toExperience_monthPrecisionAndFalseCurrent_survivesRoundTrip() {
        // Arrange
        AnalyzeResponse.Experience source = json.readValue("""
                {"startDate": "2020-05-01", "endDate": "2022-06-01",
                 "startDatePrecision": "month", "endDatePrecision": "month",
                 "isCurrent": false, "sourceText": "05/2020 - 06/2022"}
                """, AnalyzeResponse.Experience.class);

        // Act
        CVExperience target = mapper.toExperience(source, new CVs());
        String serialized = json.writeValueAsString(source);

        // Assert
        assertEquals(DatePrecision.MONTH, target.getStartDatePrecision());
        assertEquals(DatePrecision.MONTH, target.getEndDatePrecision());
        assertFalse(target.getCurrent());
        assertTrue(serialized.contains("\"isCurrent\":false"));
        assertEquals(source, json.readValue(serialized, AnalyzeResponse.Experience.class));
    }

    @Test
    void toExperience_emptyPayload_leavesEveryOptionalFieldNull() {
        // Arrange
        AnalyzeResponse.Experience source = json.readValue("{}", AnalyzeResponse.Experience.class);

        // Act
        CVExperience target = mapper.toExperience(source, new CVs());

        // Assert
        assertNull(target.getCompanyName());
        assertNull(target.getJobTitle());
        assertNull(target.getStartDate());
        assertNull(target.getEndDate());
        assertNull(target.getStartDatePrecision());
        assertNull(target.getEndDatePrecision());
        assertNull(target.getCurrent());
        assertNull(target.getSourceText());
    }

    @Test
    void toExperience_paddedCompanyAndTitle_stripsSurroundingWhitespace() {
        // Arrange
        AnalyzeResponse.Experience source = new AnalyzeResponse.Experience(
                "  ABC Corp  ", "  Developer  ", null, null, null, null, false, "Java", "src");

        // Act
        CVExperience target = mapper.toExperience(source, new CVs());

        // Assert
        assertEquals("ABC Corp", target.getCompanyName());
        assertEquals("Developer", target.getJobTitle());
    }

    @ParameterizedTest(name = "[{index}] companyName=\"{0}\"")
    @ValueSource(strings = {"", "   ", "\t\n"})
    void toExperience_blankCompanyAndTitle_becomeNull(String blank) {
        // Arrange
        AnalyzeResponse.Experience source = new AnalyzeResponse.Experience(
                blank, blank, null, null, null, null, false, "Java", "Nguồn kinh nghiệm");

        // Act
        CVExperience target = mapper.toExperience(source, new CVs());

        // Assert
        assertNull(target.getCompanyName());
        assertNull(target.getJobTitle());
        assertEquals("Nguồn kinh nghiệm", target.getSourceText());
    }

    // -------------------------------------------------------------- toEducation

    @Test
    void toEducation_fullPayload_mapsFieldOfStudyAndGraduationYear() {
        // Arrange
        AnalyzeResponse.Education source = json.readValue("""
                {"institution": "Đại học X", "degree": "Engineer",
                 "field": "Công nghệ thông tin", "graduationYear": 2021,
                 "sourceText": "Tốt nghiệp 2021"}
                """, AnalyzeResponse.Education.class);
        CVs cv = new CVs();

        // Act
        CVEducation target = mapper.toEducation(source, cv);

        // Assert
        assertSame(cv, target.getCv());
        assertEquals("Đại học X", target.getInstitution());
        assertEquals("Engineer", target.getDegree());
        assertEquals("Công nghệ thông tin", target.getFieldOfStudy());
        assertEquals(2021, target.getGraduationYear());
        assertEquals("Tốt nghiệp 2021", target.getSourceText());
    }

    @Test
    void toEducation_graduationYearOnly_neverInventsStartOrEndDate() {
        // Arrange
        AnalyzeResponse.Education source = new AnalyzeResponse.Education(
                "Đại học X", "Engineer", "CNTT", 2021, "Tốt nghiệp 2021");

        // Act
        CVEducation target = mapper.toEducation(source, new CVs());

        // Assert
        assertEquals(2021, target.getGraduationYear());
        assertNull(target.getStartDate());
        assertNull(target.getEndDate());
    }

    @Test
    void toEducation_emptyPayload_leavesInstitutionDegreeAndFieldNull() {
        // Arrange
        AnalyzeResponse.Education source = json.readValue("{}", AnalyzeResponse.Education.class);

        // Act
        CVEducation target = mapper.toEducation(source, new CVs());

        // Assert
        assertNull(target.getInstitution());
        assertNull(target.getDegree());
        assertNull(target.getFieldOfStudy());
        assertNull(target.getGraduationYear());
        assertNull(target.getSourceText());
    }

    @Test
    void toEducation_blankTextFields_becomeNullButSourceTextIsPreserved() {
        // Arrange
        AnalyzeResponse.Education source = new AnalyzeResponse.Education(
                "", "  ", " ", null, "Nguồn học vấn");

        // Act
        CVEducation target = mapper.toEducation(source, new CVs());

        // Assert
        assertNull(target.getInstitution());
        assertNull(target.getDegree());
        assertNull(target.getFieldOfStudy());
        assertEquals("Nguồn học vấn", target.getSourceText());
    }

    // --------------------------------------------------------- JSON contract

    @Test
    void deserialize_pythonPayload_mapsMatchMethodAndUnknownSkillSuggestions() {
        // Arrange
        String payload = """
                {
                  "cvId": 10,
                  "person": {"name": "Nguyễn Văn An", "email": null, "phone": null, "links": []},
                  "skills": [{"skillId": 1, "canonical": "Spring Boot", "matchMethod": "ALIAS"}],
                  "unknownSkills": [{"raw": "PostgreSQlX", "suggestions": [
                    {"canonical": "PostgreSQL", "skillId": 2, "similarity": 0.95}
                  ]}],
                  "modelVersion": "ats-nlp-1.0/full"
                }
                """;

        // Act
        AnalyzeResponse response = json.readValue(payload, AnalyzeResponse.class);

        // Assert
        assertEquals(10L, response.getCvId());
        assertEquals(MatchMethod.ALIAS, response.getSkills().get(0).matchMethod());
        assertEquals(2L, response.getUnknownSkills().get(0).suggestions().get(0).skillId());
        assertEquals(0.95, response.getUnknownSkills().get(0).suggestions().get(0).similarity());
        assertEquals("ats-nlp-1.0/full", response.getModelVersion());
    }

    @ParameterizedTest(name = "[{index}] precision=\"{0}\"")
    @ValueSource(strings = {"day", "week", "unknown"})
    void deserialize_unsupportedDatePrecision_isRejected(String precision) {
        // Arrange
        String payload = "{\"startDatePrecision\":\"" + precision + "\"}";

        // Act
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> json.readValue(payload, AnalyzeResponse.Experience.class));

        // Assert
        assertNotNull(ex.getMessage());
        assertTrue(ex.getMessage().toUpperCase(java.util.Locale.ROOT)
                .contains(precision.toUpperCase(java.util.Locale.ROOT)), ex.getMessage());
    }

    @Test
    void deserialize_unknownJsonFields_areIgnored() {
        // Arrange
        String payload = "{\"companyName\":\"ABC\",\"anUnexpectedField\":42}";

        // Act
        AnalyzeResponse.Experience source = json.readValue(payload, AnalyzeResponse.Experience.class);

        // Assert
        assertEquals("ABC", source.companyName());
    }
}
