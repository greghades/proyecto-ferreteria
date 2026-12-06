package com.ferreteriavm.api.catalog;

import com.ferreteriavm.api.catalog.dto.CategoryRequest;
import com.ferreteriavm.api.catalog.dto.CategoryResponse;
import com.ferreteriavm.api.common.DuplicateResourceException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAll() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String trimmedName = request.name().trim();
        if (categoryRepository.findByNameIgnoreCase(trimmedName).isPresent()) {
            throw new DuplicateResourceException("Ya existe una categoría con el nombre: " + trimmedName);
        }
        String description = normalizeOptionalText(request.description());
        Category saved = categoryRepository.save(new Category(trimmedName, description));
        return CategoryResponse.from(saved);
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = categoryRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada: " + id));
        String trimmedName = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(trimmedName, id)) {
            throw new DuplicateResourceException("Ya existe una categoría con el nombre: " + trimmedName);
        }
        String description = normalizeOptionalText(request.description());
        category.update(trimmedName, description);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
