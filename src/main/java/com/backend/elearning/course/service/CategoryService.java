package com.backend.elearning.course.service;

import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CategoryPostVM;
import com.backend.elearning.course.model.CategoryVM;
import java.util.List;

public interface CategoryService {

    PageResponse<CategoryVM> getPageableCategories(int pageNum, int pageSize, String keyword);

    CategoryVM create(CategoryPostVM categoryPostVM);

    CategoryVM getCategoryById(Integer categoryId);

    /** Also returns hidden categories. */
    CategoryVM getCategoryForAdmin(Integer categoryId);

    List<CategoryListGetVM> getCategoryParents();

    void update(CategoryPostVM categoryPutVM, Integer categoryId);

    void delete(Integer categoryId);

    CategoryGetVM getByName(String name);
}
