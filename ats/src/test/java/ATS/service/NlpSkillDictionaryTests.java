package ATS.service;

import ATS.dto.AnalyzeRequest;
import ATS.entities.SkillAlias;
import ATS.entities.SkillCategory;
import ATS.entities.Skills;
import ATS.repository.SkillRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link NlpSkillDictionary}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class NlpSkillDictionaryTests {

    @Test
    void snapshot_SkillWithAliasAndCategory_MapsAllFields() {
        // Arrange
        SkillRepository repository = mock(SkillRepository.class);
        Skills skill = new Skills();
        skill.setSkillId(42L);
        skill.setCanonicalName("React");
        SkillCategory category = new SkillCategory();
        category.setName("Frontend");
        skill.setCategory(category);
        SkillAlias alias = new SkillAlias();
        alias.setAliasText("React.js");
        skill.getAliases().add(alias);
        when(repository.findDictionaryWithAliases()).thenReturn(List.of(skill));

        // Act
        AnalyzeRequest.DictionarySkill entry = new NlpSkillDictionary(repository).snapshot().get(0);

        // Assert
        assertEquals(42L, entry.id());
        assertEquals("React", entry.canonical());
        assertEquals(List.of("React.js"), entry.aliases());
        assertEquals("Frontend", entry.category());
    }

    @Test
    void snapshot_SkillWithoutCategory_ReturnsNullCategory() {
        // Arrange
        SkillRepository repository = mock(SkillRepository.class);
        Skills skill = new Skills();
        skill.setSkillId(7L);
        skill.setCanonicalName("Docker");
        when(repository.findDictionaryWithAliases()).thenReturn(List.of(skill));

        // Act
        AnalyzeRequest.DictionarySkill entry = new NlpSkillDictionary(repository).snapshot().get(0);

        // Assert
        assertNull(entry.category());
        assertTrue(entry.aliases().isEmpty());
    }

    @Test
    void snapshot_EmptyDictionary_ReturnsEmptySnapshot() {
        // Arrange
        SkillRepository repository = mock(SkillRepository.class);
        when(repository.findDictionaryWithAliases()).thenReturn(List.of());

        // Act
        List<AnalyzeRequest.DictionarySkill> snapshot = new NlpSkillDictionary(repository).snapshot();

        // Assert
        assertTrue(snapshot.isEmpty());
    }
}
