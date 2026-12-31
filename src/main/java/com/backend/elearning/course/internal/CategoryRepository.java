package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Category;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Integer> {

    @Query(value = """
            select count(1)
            from Category c
            where lower(c.name) = lower(:name) and (c.id != :id or :id is null)
            """)
    Long countExistByName(@Param("name") String name, @Param("id") Integer id);

    boolean existsByParentId(Integer parentId);

    // Waits for a deletion of the category, and makes one wait until what is saved in it is committed.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from Category c where c.id = :id")
    Optional<Category> findByIdForShare(@Param("id") Integer id);

    // Native, because Hibernate locks with "for no key update", which does not wait for a new course or child category.
    @Query(value = "select * from category where id = :id for update", nativeQuery = true)
    Optional<Category> findByIdForUpdate(@Param("id") Integer id);

    @Query(value = """
            select c
            from Category c
            left join fetch c.parent
            where COALESCE(:keyword, '') = '' OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
            """)
    Page<Category> findAllCustom(Pageable pageable, @Param("keyword") String keyword);

    @Query(value = """
            select c
            from Category c
            left join fetch c.parent
            left join c.childrenList
            where c.id = :id
            """)
    Optional<Category> findByIdWithParent(@Param("id") Integer id);

    @Query(value = """
            select c
            from Category c
            left join fetch c.parent
            left join fetch c.childrenList
            where c.name = :name
            """)
    Optional<Category> findByNameCustom(@Param("name") String name);

    @Query(value = """
            select c
            from Category c
            left join fetch c.childrenList
            where c.parent IS NULL and c.publish = true
            """)
    List<Category> findAllParents();

    Optional<Category> findByName(String catName);

    @Query(value = """
            select distinct cast(found.id[1] as uuid)
            from category t
            cross join lateral regexp_matches(
                lower(concat_ws(' ', t.name, t.description)), :pattern, 'g') as found(id)
            """, nativeQuery = true)
    Set<UUID> findMediaIds(@Param("pattern") String pattern);
}
