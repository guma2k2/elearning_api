package com.backend.elearning.course.internal;

import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;
import com.backend.elearning.common.response.PageResponse;
import com.backend.elearning.course.model.Category;
import com.backend.elearning.course.model.CategoryGetVM;
import com.backend.elearning.course.model.CategoryListGetVM;
import com.backend.elearning.course.model.CategoryPostVM;
import com.backend.elearning.course.model.CategoryVM;
import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.service.CategoryService;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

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
        Sort sort = Sort.by(SORT_BY);
        sort.descending();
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
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public CategoryVM create(CategoryPostVM categoryPostVM) {
        log.info("received request: {}", categoryPostVM);
        if (categoryRepository.countExistByName(categoryPostVM.name(), null) > 0L) {
            throw new ApplicationException(ErrorCode.CATEGORY_NAME_DUPLICATED, categoryPostVM.name());
        }
        Category category = Category.builder()
                .name(categoryPostVM.name())
                .description(categoryPostVM.description())
                .publish(categoryPostVM.isPublish())
                .build();
        if (categoryPostVM.parentId() != null) {
            Category parent = categoryRepository
                    .findById(categoryPostVM.parentId())
                    .orElseThrow(
                            () -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryPostVM.parentId()));
            category.setParent(parent);
        }
        Category savedCategory = categoryRepository.saveAndFlush(category);
        return CategoryVM.fromModel(savedCategory);
    }

    @Override
    public CategoryVM getCategoryById(Integer categoryId) {
        log.info("received categoryId: {}", categoryId);
        Category category = categoryRepository
                .findByIdWithParent(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        CategoryVM categoryVM = CategoryVM.fromModel(category);
        return categoryVM;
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
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public void update(CategoryPostVM categoryPutVM, Integer categoryId) {
        log.info("received categoryPutVM: {}", categoryPutVM);
        if (categoryRepository.countExistByName(categoryPutVM.name(), categoryId) > 0l) {
            throw new ApplicationException(ErrorCode.CATEGORY_NAME_DUPLICATED, categoryPutVM.name());
        }
        Category category = categoryRepository
                .findByIdWithParent(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        category.setName(categoryPutVM.name());
        category.setDescription(categoryPutVM.description());
        category.setPublish(categoryPutVM.isPublish());
        if (categoryPutVM.parentId() == null) {
            category.setParent(null);
        } else {
            Category parentCategory = categoryRepository
                    .findById(categoryPutVM.parentId())
                    .orElseThrow(() ->
                            new ApplicationException(ErrorCode.PARENT_CATEGORY_NOT_FOUND, categoryPutVM.parentId()));

            if (!checkParent(category.getId(), parentCategory)) {
                throw new ApplicationException(ErrorCode.PARENT_CATEGORY_CANNOT_BE_ITSELF);
            }
            category.setParent(parentCategory);
        }
        categoryRepository.saveAndFlush(category);
    }

    @Override
    @CacheEvict(
            cacheNames = {
                CourseCacheConfig.CATEGORY_PARENTS,
                CourseCacheConfig.CATEGORY_BY_NAME,
                CourseCacheConfig.TOPICS_BY_CATEGORY,
                CourseCacheConfig.COURSE_SEARCH,
                CourseCacheConfig.COURSES_BY_CATEGORY
            },
            allEntries = true)
    public void delete(Integer categoryId) {
        log.info("received categoryId: {}", categoryId);
        Category category = categoryRepository
                .findByIdWithParent(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        if (category.getChildrenList().size() > 0) {
            throw new ApplicationException(ErrorCode.CATEGORY_HAS_CHILDREN);
        }
        List<Course> courses = courseRepository.findByCategoryId(categoryId);
        if (courses.size() > 0) {
            throw new ApplicationException(ErrorCode.CATEGORY_HAS_COURSES);
        }
        Category categoryWithTopic = categoryRepository
                .findByIdTopics(categoryId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, categoryId));
        if (categoryWithTopic.getTopics().size() > 0) {
            throw new ApplicationException(ErrorCode.CATEGORY_HAS_TOPICS);
        }
        categoryRepository.delete(category);
    }

    @Override
    @Cacheable(CourseCacheConfig.CATEGORY_BY_NAME)
    public CategoryGetVM getByName(String name) {
        log.info("received categoryName: {}", name);
        Category category = categoryRepository
                .findByNameCustom(name)
                .orElseThrow(() -> new ApplicationException(ErrorCode.CATEGORY_NOT_FOUND, name));
        ;
        List<Category> childrenList = category.getChildrenList();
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
