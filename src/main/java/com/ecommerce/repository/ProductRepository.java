package com.ecommerce.repository;

import com.ecommerce.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.*;

public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByCategoryCategoryId(Long c_Id);

    List<Product> findByIsActiveTrue();

    List<Product> findByCategoryCategoryIdAndIsActiveTrue(Long categoryId);
}
