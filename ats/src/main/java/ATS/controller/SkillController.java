package ATS.controller;

import ATS.dto.*;
import ATS.service.SkillManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SkillController {
    private final SkillManagementService skills;

    @GetMapping("/skills")
    @PreAuthorize("hasAuthority('SKILL_READ')")
    public List<SkillResponse> search(@RequestParam(defaultValue = "") String query) {
        return skills.search(query);
    }

    @GetMapping("/skill-categories")
    @PreAuthorize("hasAuthority('SKILL_READ')")
    public List<CategoryResponse> categories() {
        return skills.listCategories();
    }

    @PostMapping("/skills")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public SkillResponse create(@RequestBody SkillRequest request) {
        return skills.create(request);
    }

    @PutMapping("/skills/{id}")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    public SkillResponse update(@PathVariable Long id, @RequestBody SkillRequest request) {
        return skills.update(id, request);
    }

    @DeleteMapping("/skills/{id}")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        skills.delete(id);
    }

    @GetMapping("/skills/{id}/aliases")
    @PreAuthorize("hasAuthority('SKILL_READ')")
    public List<AliasResponse> aliases(@PathVariable Long id) {
        return skills.listAliases(id);
    }

    @PostMapping("/skills/{id}/aliases")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public AliasResponse alias(@PathVariable Long id, @RequestBody AliasRequest request) {
        return skills.addAlias(id, request.aliasText());
    }

    @DeleteMapping("/skills/{id}/aliases/{aliasId}")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAlias(@PathVariable Long id, @PathVariable Long aliasId) {
        skills.deleteAlias(id, aliasId);
    }

    @PostMapping("/skill-categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    public CategoryResponse createCategory(@RequestBody CategoryRequest request) {
        return skills.saveCategory(null, request);
    }

    @PutMapping("/skill-categories/{id}")
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    public CategoryResponse updateCategory(@PathVariable Long id, @RequestBody CategoryRequest request) {
        return skills.saveCategory(id, request);
    }

    @DeleteMapping("/skill-categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SKILL_MANAGE')")
    public void deleteCategory(@PathVariable Long id) { skills.deleteCategory(id); }

    public record AliasRequest(String aliasText) {}
}
