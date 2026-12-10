package com.ecommerce.service;

import com.ecommerce.dto.request.CategoryRequest;
import com.ecommerce.dto.response.CategoryResponse;
import com.ecommerce.entity.Category;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CategoryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public CategoryResponse create(CategoryRequest request) {
        if(categoryRepository.existsByName(request.getName())) {
            throw new BadRequestException("Category with name : " + request.getName() + " already exists.");
        }

        Category category = new Category();
        category.setName(request.getName());
        return toResponse(categoryRepository.save(category));
    }

    public List<CategoryResponse> getAll() {
        return categoryRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public CategoryResponse getById(Long id) {
        return toResponse(findOrThrow(id));
    }

    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = findOrThrow(id);
        if(!category.getName().equals(request.getName()) &&
                categoryRepository.existsByName(request.getName())) {
            throw new BadRequestException("Category with name: " + request.getName() + " already exists.");
        }

        category.setName(request.getName());
        return toResponse(categoryRepository.save(category));
    }

    public void delete(Long id) {
        Category category = findOrThrow(id);

        if(!category.getProducts().isEmpty()) {
            throw new BadRequestException("Cannot delete category '" + category.getName() + "' - it still has " +
                    category.getProducts().size() + " product(s) assigned to it");
        }
        categoryRepository.delete(category);
    }


    // ---- helper function ----
    private CategoryResponse toResponse(Category c) {
        return new CategoryResponse(c.getCategoryId(), c.getName());
    }

    public Category findOrThrow(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));
    }
}
