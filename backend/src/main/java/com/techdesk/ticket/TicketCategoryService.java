package com.techdesk.ticket;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.common.ConflictException;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.TextNormalizer;

/**
 * Ticket categories. Categories are deactivated rather than deleted, so existing
 * tickets keep their category.
 */
@Service
public class TicketCategoryService {

    private final TicketCategoryRepository categoryRepository;

    public TicketCategoryService(TicketCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<TicketCategoryResponse> findCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(TicketCategoryResponse::from).toList();
    }

    @Transactional
    public TicketCategoryResponse createCategory(TicketCategoryRequest request) {
        String name = request.name().trim();
        requireUniqueName(name, null);
        TicketCategory category = new TicketCategory(name, TextNormalizer.trimToNull(request.description()));
        category.setActive(request.active() == null || request.active());
        return TicketCategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public TicketCategoryResponse updateCategory(Long id, TicketCategoryRequest request) {
        TicketCategory category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category", id));
        String name = request.name().trim();
        requireUniqueName(name, id);
        category.setName(name);
        category.setDescription(TextNormalizer.trimToNull(request.description()));
        category.setActive(request.active() == null || request.active());
        return TicketCategoryResponse.from(category);
    }

    private void requireUniqueName(String name, Long currentId) {
        categoryRepository.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(currentId))
                .ifPresent(other -> {
                    throw new ConflictException("A category named " + other.getName() + " already exists");
                });
    }
}
