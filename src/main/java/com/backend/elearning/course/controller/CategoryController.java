package com.backend.elearning.course.controller;

import com.backend.elearning.common.constant.Constants;
import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CategoryPostVM;
import com.backend.elearning.course.model.CategoryVM;
import com.backend.elearning.course.service.CategoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/category/{id}")
    public ResponseEntity<ApiResponse<CategoryVM>> getCategoryById(@PathVariable("id") Integer categoryId) {
        CategoryVM categoryVM = categoryService.getCategoryById(categoryId);
        return ResponseEntity.ok(ApiResponse.success(categoryVM));
    }

    @GetMapping("/category/name/{name}")
    public ResponseEntity<ApiResponse<CategoryGetVM>> getCategoryByName(@PathVariable("name") String name) {
        CategoryGetVM categoryGetVM = categoryService.getByName(name);
        return ResponseEntity.ok(ApiResponse.success(categoryGetVM));
    }

    @GetMapping("/category/parents")
    public ResponseEntity<ApiResponse<List<CategoryListGetVM>>> getCategoryParents() {
        List<CategoryListGetVM> categoryListGetVMS = categoryService.getCategoryParents();
        return ResponseEntity.ok(ApiResponse.success(categoryListGetVMS));
    }

    @GetMapping("/admin/category/{id}")
    public ResponseEntity<ApiResponse<CategoryVM>> getCategoryForAdmin(@PathVariable("id") Integer categoryId) {
        return ResponseEntity.ok(ApiResponse.success(categoryService.getCategoryForAdmin(categoryId)));
    }

    @GetMapping("/admin/category/paging")
    public ResponseEntity<ApiResponse<PageResponse<CategoryVM>>> getPageableCategory(
            @RequestParam(value = "pageNum", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_NUMBER)
                    @Min(value = 0, message = Constants.PageableConstant.INVALID_PAGE_NUMBER)
                    int pageNum,
            @RequestParam(value = "pageSize", defaultValue = Constants.PageableConstant.DEFAULT_PAGE_SIZE)
                    @Min(value = 1, message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    @Max(
                            value = Constants.PageableConstant.MAX_PAGE_SIZE,
                            message = Constants.PageableConstant.INVALID_PAGE_SIZE)
                    int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword) {

        PageResponse<CategoryVM> pageableCategories = categoryService.getPageableCategories(pageNum, pageSize, keyword);
        return ResponseEntity.ok(ApiResponse.success(pageableCategories));
    }

    @PostMapping("/admin/category")
    public ResponseEntity<ApiResponse<CategoryVM>> create(@Valid @RequestBody CategoryPostVM categoryPostVM) {
        CategoryVM categoryVM = categoryService.create(categoryPostVM);
        return ResponseEntity.ok(ApiResponse.success(categoryVM));
    }

    @PutMapping("/admin/category/{id}")
    public ResponseEntity<ApiResponse<CategoryVM>> update(
            @Valid @RequestBody CategoryPostVM categoryPostVM, @PathVariable("id") Integer id) {
        categoryService.update(categoryPostVM, id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @DeleteMapping("/admin/category/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable("id") Integer id) {
        categoryService.delete(id);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
