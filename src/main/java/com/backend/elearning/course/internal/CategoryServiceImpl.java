package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CategoryPostVM;
import com.backend.elearning.course.model.CategoryVM;
import com.backend.elearning.course.service.CategoryService;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private static final String SORT_BY = "updatedAt";
    private final CourseRepository courseRepository;

    public CategoryServiceImpl(CategoryRepository categoryRepository, CourseRepository courseRepository) {
        this.categoryRepository = categoryRepository;
        this.courseRepository = courseRepository;
    }

    @Override
    public PageResponse<CategoryVM> getPageableCategories(int pageNum, int pageSize, String keyword) {
        log.info("received pageNum: {}, pageSize: {}, keyword: {}", pageNum, pageSize, keyword);
        List<CategoryVM> categoryGetVms = new ArrayList<>();
        Sort sort = Sort.by(Sort.Direction.DESC, SORT_BY, "id");
        Pageable pageable = PageRequest.of(pageNum, pageSize, sort);
        Page<Category> categoryPage = categoryRepository.findAllCustom(pageable, keyword);
        List<Category> categories = categoryPage.getContent();
        for (Category category : categories) {
            categoryGetVms.add(CategoryVM.fromModel(category));
        }
        return new PageResponse<>(
                pageNum, pageSize, categoryPage.getTotalPages(), categoryPage.getTotalElements(), categoryGetVms);
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.CATEGORY_PARENTS,
                CourseCacheConfig.CATEGORY_BY_NAME,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    @Transactional
    public CategoryVM create(CategoryPostVM categoryPostVM) {
        log.info("received request: {}", categoryPostVM);
        requireUnusedName(categoryPostVM.name(), null);
        Category category = Category.builder()
                .name(categoryPostVM.name())
                .description(categoryPostVM.description())
                .publish(categoryPostVM.isPublish())
                .build();
        if (categoryPostVM.parentId() != null) {
            Category parent = categoryRepository
                    .findByIdForShare(categoryPostVM.parentId())
                    .orElseThrow(
                            () -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryPostVM.parentId()));
            requireLevelOne(parent);
            category.setParent(parent);
        }
        return CategoryVM.fromModel(saveWithUniqueName(category));
    }

    @Override
    public CategoryVM getCategoryById(Integer categoryId) {
        log.info("received categoryId: {}", categoryId);
        Category category = categoryRepository
                .findByIdWithParent(categoryId)
                .filter(Category::isVisible)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        CategoryVM categoryVM = CategoryVM.fromModel(category);
        return categoryVM;
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryVM getCategoryForAdmin(Integer categoryId) {
        return categoryRepository
                .findByIdWithParent(categoryId)
                .map(CategoryVM::fromModel)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
    }

    @Override
    @Cacheable(CourseCacheConfig.CATEGORY_PARENTS)
    public List<CategoryListGetVM> getCategoryParents() {
        List<Category> categoryParentList = categoryRepository.findAllParents();
        List<CategoryListGetVM> categoryListGetVMs =
                categoryParentList.stream().map(CategoryListGetVM::fromModel).toList();
        return categoryListGetVMs;
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.CATEGORY_PARENTS,
                CourseCacheConfig.CATEGORY_BY_NAME,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    @Transactional
    public void update(CategoryPostVM categoryPutVM, Integer categoryId) {
        log.info("received categoryPutVM: {}", categoryPutVM);
        Category category = categoryRepository
                .findByIdWithParent(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        if (!categoryPutVM.name().equals(category.getName())) {
            requireUnusedName(categoryPutVM.name(), categoryId);
        }
        // Before any change to the category, because its queries would write the change without the check of the name.
        Category parent = findParent(category, categoryPutVM.parentId());
        category.setName(categoryPutVM.name());
        category.setDescription(categoryPutVM.description());
        category.setPublish(categoryPutVM.isPublish());
        category.setParent(parent);
        saveWithUniqueName(category);
    }

    /** The levels are only checked for a new parent, so a category that is already too deep can still be changed. */
    private @Nullable Category findParent(Category category, @Nullable Integer parentId) {
        Category oldParent = category.getParent();
        if (parentId == null) {
            return null;
        }
        if (oldParent != null && parentId.equals(oldParent.getId())) {
            return oldParent;
        }
        Category parent = categoryRepository
                .findByIdForShare(parentId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.PARENT_CATEGORY_NOT_FOUND, parentId));
        if (!checkParent(category.getId(), parent)) {
            throw new ApplicationException(ErrorCode.PARENT_CATEGORY_CANNOT_BE_ITSELF);
        }
        requireLevelOne(parent);
        if (categoryRepository.existsByParentId(category.getId())) {
            throw new ApplicationException(ErrorCode.CATEGORY_TOO_DEEP);
        }
        return parent;
    }

    private static void requireLevelOne(Category parent) {
        if (parent.getParent() != null) {
            throw new ApplicationException(ErrorCode.CATEGORY_TOO_DEEP);
        }
    }

    private void requireUnusedName(String name, @Nullable Integer categoryId) {
        if (categoryRepository.countExistByName(name, categoryId) > 0L) {
            throw new ApplicationException(ErrorCode.CATEGORY_NAME_DUPLICATED, name);
        }
    }

    private Category saveWithUniqueName(Category category) {
        try {
            return categoryRepository.saveAndFlush(category);
        } catch (DataIntegrityViolationException _) {
            // Another category took the name after it was checked.
            throw new ApplicationException(ErrorCode.CATEGORY_NAME_DUPLICATED, category.getName());
        }
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.CATEGORY_PARENTS,
                CourseCacheConfig.CATEGORY_BY_NAME,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    @Transactional
    public void delete(Integer categoryId) {
        log.info("received categoryId: {}", categoryId);
        Category category = categoryRepository
                .findByIdForUpdate(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        if (categoryRepository.existsByParentId(categoryId)) {
            throw new ApplicationException(ErrorCode.CATEGORY_HAS_CHILDREN);
        }
        if (courseRepository.existsByCategoryId(categoryId)) {
            throw new ApplicationException(ErrorCode.CATEGORY_HAS_COURSES);
        }
        categoryRepository.delete(category);
    }

    @Override
    @Cacheable(CourseCacheConfig.CATEGORY_BY_NAME)
    public CategoryGetVM getByName(String name) {
        log.info("received categoryName: {}", name);
        Category category = categoryRepository
                .findByNameCustom(name)
                .filter(Category::isVisible)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, name));
        ;
        List<Category> childrenList =
                category.getChildrenList().stream().filter(Category::isVisible).toList();
        if (childrenList.size() > 0) {
            List<CategoryGetVM> childVMs = childrenList.stream()
                    .map(cat -> CategoryGetVM.fromModel(cat, new ArrayList<>()))
                    .toList();
            return CategoryGetVM.fromModel(category, childVMs);
        }
        return CategoryGetVM.fromModel(category, new ArrayList<>());
    }

    public boolean checkParent(Integer id, Category category) {
        if (id.equals(category.getId())) {
            return false;
        }
        if (category.getParent() != null) {
            return checkParent(id, category.getParent());
        }
        return true;
    }
}
