package com.financepro.repository;

import com.financepro.model.Category;
import com.financepro.model.CategoryType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoryRepository extends JpaRepository<Category, Integer> {
    List<Category> findByTypeOrderByNameAsc(CategoryType type);
}
