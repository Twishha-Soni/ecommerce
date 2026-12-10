package com.ecommerce.service;

import com.ecommerce.dto.request.ProductRequest;
import com.ecommerce.dto.response.ProductResponse;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Product;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CategoryRepository;
import com.ecommerce.repository.OrderItemRepository;
import com.ecommerce.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryService categoryService;
    private final OrderItemRepository orderItemRepository;

    public ProductService(ProductRepository productRepository, CategoryService categoryService, OrderItemRepository orderItemRepository) {
        this.productRepository = productRepository;
        this.categoryService = categoryService;
        this.orderItemRepository = orderItemRepository;
    }

    public ProductResponse create(ProductRequest request) {
        Category category = categoryService.findOrThrow(request.getCateogoryId());

        Product product = new Product();
        mapRequestToEntity(request, product, category);
        return toResponse(productRepository.save(product));
    }

    public List<ProductResponse> getAll() {
        return productRepository.findByIsActiveTrue()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public ProductResponse getById(Long id) {
        return toResponse(findOrThrow(id));
    }

    public List<ProductResponse> getByCategory(Long categoryId) {
        categoryService.findOrThrow(categoryId);
        return productRepository.findByCategoryCategoryIdAndIsActiveTrue((categoryId))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public ProductResponse update(Long id, ProductRequest request) {
        Product product = findOrThrow(id);

        if (!product.isActive()) {
            throw new BadRequestException(
                    "Product '" + product.getName() + "' is no longer available");
        }
        Category category = categoryService.findOrThrow(request.getCateogoryId());
        
        mapRequestToEntity(request, product, category);
        return toResponse(productRepository.save(product));
    }

    public void delete(Long id) {
        Product product = findOrThrow(id);

        if(orderItemRepository.existsByProductProductId(id)) {
            // product has order history - soft delete only - isActive - false
            product.setActive(false);
            productRepository.save(product);
        } else {
            //if no order history - safe to hard delete
            productRepository.delete(product);
        }
    }


    // ---- helper functions ----
    public Product findOrThrow(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + id));
    }

    private void mapRequestToEntity(ProductRequest request, Product p, Category c) {
        p.setName(request.getName());
        p.setDescription(request.getDescription());
        p.setPrice(request.getPrice());
        p.setStockQuantity(request.getStockQuantity());
        p.setCategory(c);
    }

    private ProductResponse toResponse(Product p) {
        return new ProductResponse(
                p.getProductId(),
                p.getName(),
                p.getDescription(),
                p.getPrice(),
                p.getStockQuantity(),
                p.getCategory().getCategoryId(),
                p.getCategory().getName());
    }
}
