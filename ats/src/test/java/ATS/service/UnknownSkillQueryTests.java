package ATS.service;

import ATS.dto.PageResponse;
import ATS.entities.SkillAlias;
import ATS.entities.Skills;
import ATS.repository.CVRepository;
import ATS.repository.SkillRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link UnknownSkillQuery}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class UnknownSkillQueryTests {

    private CVRepository cvs;
    private SkillRepository skills;
    private UnknownSkillQuery query;

    @BeforeEach
    void setUp() {
        cvs = mock(CVRepository.class);
        skills = mock(SkillRepository.class);
        query = new UnknownSkillQuery(cvs, skills, JsonMapper.builder().build());
    }

    private void givenKnownSkill(String canonicalName, String alias) {
        Skills skill = new Skills();
        skill.setCanonicalName(canonicalName);
        SkillAlias skillAlias = new SkillAlias();
        skillAlias.setAliasText(alias);
        skill.getAliases().add(skillAlias);
        when(skills.findDictionaryWithAliases()).thenReturn(List.of(skill));
    }

    @Test
    void list_DuplicateAndKnownRawSkills_CountsEachCvOnce() {
        // Arrange
        givenKnownSkill("Java", "JDK");
        when(cvs.findCompletedNlpSnapshots()).thenReturn(List.of(
                "{\"unknownSkills\":[{\"raw\":\"Qz Framework\"},{\"raw\":\"QZ  Framework\"},"
                        + "{\"raw\":\"Ｊａｖａ\"},{\"raw\":\"jdk\"}]}",
                "{\"unknownSkills\":[{\"raw\":\"Qz Framework\"},{\"raw\":\"Other\"}]}"));

        // Act
        PageResponse<UnknownSkillQuery.Item> result = query.list(0, 25, "");

        // Assert
        assertEquals(2, result.getTotalElements());
        assertEquals(2, result.getContent().get(0).cvCount());
        assertEquals("Qz Framework", result.getContent().get(0).name());
    }

    @Test
    void list_MalformedAndNonArraySnapshots_AreIgnored() {
        // Arrange
        when(cvs.findCompletedNlpSnapshots()).thenReturn(List.of("not-json", "{}"));

        // Act
        PageResponse<UnknownSkillQuery.Item> result = query.list(0, 25, "");

        // Assert
        assertEquals(0, result.getTotalElements());
        assertTrue(result.getContent().isEmpty());
    }

    @Test
    void list_FilterQuery_ReturnsOnlyMatchingNames() {
        // Arrange
        when(cvs.findCompletedNlpSnapshots()).thenReturn(List.of(
                "{\"unknownSkills\":[{\"raw\":\"Qz Framework\"},{\"raw\":\"Other\"}]}"));

        // Act
        PageResponse<UnknownSkillQuery.Item> result = query.list(0, 25, "other");

        // Assert
        assertEquals(1, result.getTotalElements());
        assertEquals("Other", result.getContent().get(0).name());
    }

    @Test
    void list_PageSizeAboveMaximum_ThrowsBadRequest() {
        // Arrange
        int page = 0;
        int size = 101;

        // Act
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> query.list(page, size, ""));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void list_NegativePageNumber_ThrowsBadRequest() {
        // Arrange
        int page = -1;
        int size = 10;

        // Act
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> query.list(page, size, ""));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
