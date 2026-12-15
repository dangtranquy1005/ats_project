package ATS.service;

import ATS.dto.AliasResponse;
import ATS.dto.CategoryRequest;
import ATS.dto.CategoryResponse;
import ATS.dto.SkillRequest;
import ATS.dto.SkillResponse;
import ATS.entities.CVSkills;
import ATS.entities.JobRequiredSkill;
import ATS.entities.SkillAlias;
import ATS.entities.SkillCategory;
import ATS.entities.Skills;
import ATS.enums.SkillType;
import ATS.repository.SkillAliasRepository;
import ATS.repository.SkillCategoryRepository;
import ATS.repository.SkillRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests cho {@link SkillManagementService}. Mỗi test theo cấu trúc
 * Arrange - Act - Assert và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class SkillManagementServiceTests {

    private static final long REACT_ID = 1L;
    private static final long SAVED_ID = 9L;

    private SkillRepository skills;
    private SkillCategoryRepository categories;
    private SkillAliasRepository aliases;
    private JdbcTemplate jdbc;
    private SkillManagementService service;
    private Skills react;

    @BeforeEach
    void setUp() {
        skills = mock(SkillRepository.class);
        categories = mock(SkillCategoryRepository.class);
        aliases = mock(SkillAliasRepository.class);
        jdbc = mock(JdbcTemplate.class);
        service = new SkillManagementService(skills, categories, aliases, jdbc);

        react = skill(REACT_ID, "React");
        when(skills.findById(REACT_ID)).thenReturn(Optional.of(react));
        when(skills.findAll()).thenReturn(List.of(react));
        when(skills.save(any(Skills.class))).thenAnswer(invocation -> {
            Skills saved = invocation.getArgument(0);
            saved.setSkillId(SAVED_ID);
            return saved;
        });
    }

    // ------------------------------------------------------------------ search

    @Test
    void search_aliasWithDifferentCaseAndPadding_returnsCanonicalSkill() {
        // Arrange
        react.getAliases().add(alias(react, "React.js"));

        // Act
        List<SkillResponse> result = service.search("  REACT.JS ");

        // Assert
        assertEquals(1, result.size());
        assertEquals(REACT_ID, result.get(0).getSkillId());
        assertEquals("React", result.get(0).getCanonicalName());
    }

    @Test
    void search_blankQuery_returnsEverySkill() {
        // Arrange
        when(skills.findAll()).thenReturn(List.of(skill(2L, "Vue"), react));

        // Act
        List<SkillResponse> result = service.search("   ");

        // Assert
        assertEquals(2, result.size());
    }

    @Test
    void search_nullQuery_returnsEverySkill() {
        // Arrange
        String query = null;

        // Act
        List<SkillResponse> result = service.search(query);

        // Assert
        assertEquals(1, result.size());
        assertEquals(REACT_ID, result.get(0).getSkillId());
    }

    @Test
    void search_queryWithoutAnyMatch_returnsEmptyList() {
        // Arrange
        String query = "kubernetes";

        // Act
        List<SkillResponse> result = service.search(query);

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    void search_mixedCaseNames_returnsSkillsSortedByCanonicalName() {
        // Arrange
        when(skills.findAll()).thenReturn(List.of(skill(3L, "vue"), skill(2L, "Angular"), react));

        // Act
        List<SkillResponse> result = service.search("");

        // Assert
        assertEquals(List.of("Angular", "React", "vue"), result.stream().map(SkillResponse::getCanonicalName).toList());
    }

    @Test
    void search_skillInUse_reportsInUseFlag() {
        // Arrange
        react.getJobRequiredSkills().add(new JobRequiredSkill());

        // Act
        List<SkillResponse> result = service.search("react");

        // Assert
        assertTrue(result.get(0).isInUse());
    }

    // ------------------------------------------------------------------ create

    @Test
    void create_validRequest_collapsesWhitespaceAndPersistsNormalizedSkill() {
        // Arrange
        SkillRequest request = request("  Node.JS   Runtime  ", SkillType.TECHNICAL, null);

        // Act
        SkillResponse response = service.create(request);

        // Assert
        assertEquals("Node.JS Runtime", response.getCanonicalName());
        assertEquals(SkillType.TECHNICAL, response.getSkillType());
        assertEquals(SAVED_ID, response.getSkillId());
        verify(skills).save(argThat(s -> "Node.JS Runtime".equals(s.getCanonicalName())));
    }

    @Test
    void create_duplicateNameWithDifferentCase_throwsConflict() {
        // Arrange
        SkillRequest request = request("REACT", SkillType.TECHNICAL, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_unicodeFullWidthEquivalentOfExistingName_throwsConflict() {
        // Arrange
        SkillRequest request = request("\uFF32\uFF45\uFF41\uFF43\uFF54", SkillType.TECHNICAL, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_nameMatchingExistingAlias_throwsConflict() {
        // Arrange
        when(aliases.findAllWithSkills()).thenReturn(List.of(alias(react, "React.js")));
        SkillRequest request = request("react.js", SkillType.TECHNICAL, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_missingSkillType_throwsBadRequest() {
        // Arrange
        SkillRequest request = request("Node.js", null, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @ParameterizedTest(name = "[{index}] canonicalName=\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void create_blankCanonicalName_throwsBadRequest(String canonicalName) {
        // Arrange
        SkillRequest request = request(canonicalName, SkillType.TECHNICAL, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_canonicalNameLongerThan255Characters_throwsBadRequest() {
        // Arrange
        SkillRequest request = request("a".repeat(256), SkillType.TECHNICAL, null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_unknownCategory_throwsBadRequest() {
        // Arrange
        when(categories.findById(42L)).thenReturn(Optional.empty());
        SkillRequest request = request("Node.js", SkillType.TECHNICAL, 42L);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(skills, never()).save(any());
    }

    @Test
    void create_knownCategory_linksCategoryOnResponse() {
        // Arrange
        SkillCategory backend = category(5L, "Backend");
        when(categories.findById(5L)).thenReturn(Optional.of(backend));
        SkillRequest request = request("Node.js", SkillType.TECHNICAL, 5L);

        // Act
        SkillResponse response = service.create(request);

        // Assert
        assertEquals(5L, response.getCategoryId());
        assertEquals("Backend", response.getCategoryName());
    }

    @Test
    void create_everyMutation_locksDictionaryBeforeWriting() {
        // Arrange
        SkillRequest request = request("Node.js", SkillType.TECHNICAL, null);

        // Act
        service.create(request);

        // Assert
        verify(jdbc).execute(contains("LOCK TABLE tbl_skill_category, tbl_skills, tbl_skill_alias"));
    }

    // ------------------------------------------------------------------ update

    @Test
    void update_existingSkill_renamesAndChangesType() {
        // Arrange
        SkillRequest request = request("ReactJS", SkillType.TECHNICAL, null);

        // Act
        SkillResponse response = service.update(REACT_ID, request);

        // Assert
        assertEquals("ReactJS", response.getCanonicalName());
        assertEquals(SkillType.TECHNICAL, react.getType());
        verify(skills, never()).save(any());
    }

    @Test
    void update_sameSkillKeepingOwnName_isNotTreatedAsDuplicate() {
        // Arrange
        SkillRequest request = request("  react ", SkillType.TECHNICAL, null);

        // Act
        SkillResponse response = service.update(REACT_ID, request);

        // Assert
        assertEquals("react", response.getCanonicalName());
        assertEquals(REACT_ID, response.getSkillId());
    }

    @Test
    void update_unknownSkill_throwsNotFound() {
        // Arrange
        when(skills.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.update(404L, request("Node.js", SkillType.TECHNICAL, null)));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void update_withoutCategoryId_clearsExistingCategory() {
        // Arrange
        react.setCategory(category(5L, "Frontend"));

        // Act
        SkillResponse response = service.update(REACT_ID, request("React", SkillType.TECHNICAL, null));

        // Assert
        assertNull(response.getCategoryId());
        assertNull(response.getCategoryName());
    }

    // ------------------------------------------------------------------ delete

    @Test
    void delete_unusedSkill_deletesSkill() {
        // Arrange
        Long skillId = REACT_ID;

        // Act
        service.delete(skillId);

        // Assert
        verify(skills).delete(react);
    }

    @Test
    void delete_skillReferencedByJob_throwsConflictAndKeepsSkill() {
        // Arrange
        react.getJobRequiredSkills().add(new JobRequiredSkill());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(REACT_ID));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(skills, never()).delete(any());
    }

    @Test
    void delete_skillReferencedByCv_throwsConflictAndKeepsSkill() {
        // Arrange
        react.getCvSkills().add(new CVSkills());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(REACT_ID));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(skills, never()).delete(any());
    }

    @Test
    void delete_unknownSkill_throwsNotFound() {
        // Arrange
        when(skills.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.delete(404L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(skills, never()).delete(any());
    }

    // ------------------------------------------------------------ alias listing

    @Test
    void listAliases_existingSkill_mapsRepositoryRows() {
        // Arrange
        when(aliases.findBySkillId(REACT_ID)).thenReturn(List.of(alias(react, "React.js")));

        // Act
        List<AliasResponse> result = service.listAliases(REACT_ID);

        // Assert
        assertEquals(1, result.size());
        assertEquals("React.js", result.get(0).getAliasText());
        assertEquals(REACT_ID, result.get(0).getSkillId());
    }

    @Test
    void listAliases_unknownSkill_throwsNotFound() {
        // Arrange
        when(skills.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.listAliases(404L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(aliases);
    }

    // ------------------------------------------------------------- alias writes

    @Test
    void addAlias_validText_savesTrimmedAliasForSkill() {
        // Arrange
        String aliasText = "  React JS  ";

        // Act
        AliasResponse response = service.addAlias(REACT_ID, aliasText);

        // Assert
        assertEquals("React JS", response.getAliasText());
        assertEquals(REACT_ID, response.getSkillId());
        verify(aliases).save(argThat(a -> "React JS".equals(a.getAliasText()) && a.getSkill() == react));
    }

    @Test
    void addAlias_existingAliasWithDifferentCaseAndPadding_throwsConflict() {
        // Arrange
        when(aliases.findAllWithSkills()).thenReturn(List.of(alias(react, "React.js")));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.addAlias(REACT_ID, " REACT.JS "));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(aliases, never()).save(any());
    }

    @Test
    void addAlias_textEqualToCanonicalNameOfAnotherSkill_throwsConflict() {
        // Arrange
        Skills vue = skill(2L, "Vue");
        when(skills.findById(2L)).thenReturn(Optional.of(vue));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.addAlias(2L, "react"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(aliases, never()).save(any());
    }

    @Test
    void addAlias_skillAlreadyHolding64Aliases_throwsBadRequest() {
        // Arrange
        for (int i = 0; i < 64; i++) {
            react.getAliases().add(alias(react, "variant-" + i));
        }

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.addAlias(REACT_ID, "another variant"));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(aliases, never()).save(any());
    }

    @ParameterizedTest(name = "[{index}] aliasText=\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void addAlias_blankText_throwsBadRequest(String aliasText) {
        // Arrange
        String blankAliasText = aliasText;

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.addAlias(REACT_ID, blankAliasText));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(aliases, never()).save(any());
    }

    @Test
    void addAlias_unknownSkill_throwsNotFound() {
        // Arrange
        when(skills.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.addAlias(404L, "React.js"));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(aliases, never()).save(any());
    }

    @Test
    void deleteAlias_aliasBelongingToSkill_deletesAlias() {
        // Arrange
        SkillAlias stored = alias(react, "React.js");
        when(aliases.findByIdAndSkillId(3L, REACT_ID)).thenReturn(Optional.of(stored));

        // Act
        service.deleteAlias(REACT_ID, 3L);

        // Assert
        verify(aliases).delete(stored);
    }

    @Test
    void deleteAlias_unknownAlias_throwsNotFound() {
        // Arrange
        when(aliases.findByIdAndSkillId(99L, REACT_ID)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteAlias(REACT_ID, 99L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(aliases, never()).delete(any());
    }

    @Test
    void deleteAlias_unknownSkill_throwsNotFound() {
        // Arrange
        when(skills.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteAlias(404L, 3L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(aliases);
    }

    // ---------------------------------------------------------------- categories

    @Test
    void listCategories_multipleCategories_returnsThemSortedByName() {
        // Arrange
        when(categories.findAll()).thenReturn(List.of(category(2L, "Backend"), category(1L, "AI")));

        // Act
        List<CategoryResponse> result = service.listCategories();

        // Assert
        assertEquals(List.of("AI", "Backend"), result.stream().map(CategoryResponse::getCategoryName).toList());
    }

    @Test
    void saveCategory_newCategory_persistsTrimmedName() {
        // Arrange
        when(categories.findAll()).thenReturn(List.of());
        when(categories.saveAndFlush(any(SkillCategory.class))).thenAnswer(invocation -> {
            SkillCategory saved = invocation.getArgument(0);
            saved.setCategoryId(7L);
            return saved;
        });

        // Act
        CategoryResponse response = service.saveCategory(null, new CategoryRequest("  Backend  ", "Server side"));

        // Assert
        assertEquals("Backend", response.getCategoryName());
        assertEquals("Server side", response.getDescription());
        assertEquals(7L, response.getCategoryId());
    }

    @Test
    void saveCategory_duplicateNameInDifferentCase_throwsConflict() {
        // Arrange
        when(categories.findAll()).thenReturn(List.of(category(5L, "backend")));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.saveCategory(null, new CategoryRequest("BACKEND", null)));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void saveCategory_existingCategoryKeepingOwnName_isNotTreatedAsDuplicate() {
        // Arrange
        SkillCategory backend = category(5L, "Backend");
        when(categories.findAll()).thenReturn(List.of(backend));
        when(categories.findById(5L)).thenReturn(Optional.of(backend));
        when(categories.saveAndFlush(any(SkillCategory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        CategoryResponse response = service.saveCategory(5L, new CategoryRequest("Backend", "Updated"));

        // Assert
        assertEquals("Updated", response.getDescription());
        assertEquals(5L, response.getCategoryId());
    }

    @ParameterizedTest(name = "[{index}] descriptionLength={0}")
    @ValueSource(ints = {256, 300})
    void saveCategory_descriptionLongerThan255Characters_throwsBadRequest(int length) {
        // Arrange
        CategoryRequest request = new CategoryRequest("Backend", "x".repeat(length));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.saveCategory(null, request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void saveCategory_unknownId_throwsNotFound() {
        // Arrange
        when(categories.findAll()).thenReturn(List.of());
        when(categories.findById(42L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.saveCategory(42L, new CategoryRequest("Backend", null)));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(categories, never()).saveAndFlush(any());
    }

    @Test
    void deleteCategory_withoutSkillsOrChildren_deletesCategory() {
        // Arrange
        SkillCategory empty = category(5L, "Empty");
        when(categories.findById(5L)).thenReturn(Optional.of(empty));

        // Act
        service.deleteCategory(5L);

        // Assert
        verify(categories).delete(empty);
    }

    @Test
    void deleteCategory_stillHoldingSkills_throwsConflict() {
        // Arrange
        SkillCategory used = category(5L, "Backend");
        used.getSkills().add(react);
        when(categories.findById(5L)).thenReturn(Optional.of(used));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteCategory(5L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(categories, never()).delete(any());
    }

    @Test
    void deleteCategory_stillHoldingChildren_throwsConflict() {
        // Arrange
        SkillCategory parent = category(5L, "Programming");
        parent.getChildren().add(category(6L, "Backend"));
        when(categories.findById(5L)).thenReturn(Optional.of(parent));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteCategory(5L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(categories, never()).delete(any());
    }

    @Test
    void deleteCategory_unknownCategory_throwsNotFound() {
        // Arrange
        when(categories.findById(404L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.deleteCategory(404L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(categories, never()).delete(any());
    }

    // ------------------------------------------------------------------- helpers

    private static Skills skill(long id, String name) {
        Skills skill = new Skills();
        skill.setSkillId(id);
        skill.setCanonicalName(name);
        skill.setType(SkillType.TECHNICAL);
        return skill;
    }

    private static SkillCategory category(long id, String name) {
        SkillCategory category = new SkillCategory();
        category.setCategoryId(id);
        category.setName(name);
        return category;
    }

    private static SkillAlias alias(Skills skill, String text) {
        SkillAlias alias = new SkillAlias();
        alias.setAliasText(text);
        alias.setSkill(skill);
        return alias;
    }

    private static SkillRequest request(String canonicalName, SkillType type, Long categoryId) {
        return new SkillRequest(canonicalName, null, type, categoryId);
    }
}
