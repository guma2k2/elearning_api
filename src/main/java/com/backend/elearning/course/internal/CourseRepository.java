package com.backend.elearning.course.internal;

import com.backend.elearning.course.model.Course;
import com.backend.elearning.course.model.CourseStatus;
import com.backend.elearning.course.model.ELevel;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    // Locked so that status changes and content edits of one course run one after the other.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> findByIdForUpdate(@Param("id") Long id);

    /**
     * Held until the transaction ends, so that two courses cannot take the same title or slug at the same time. A row
     * lock is not enough, because a new course has no row yet.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('course.title_and_slug'))", nativeQuery = true)
    Integer lockTitlesAndSlugs();

    @Query("select c.slug from Course c where c.slug = :slug or c.slug like concat(:slug, '-%')")
    Set<String> findSlugsStartingWith(@Param("slug") String slug);

    @Modifying
    @Query("update Course c set c.contentUpdatedAt = :time where c.id = :id")
    void updateContentUpdatedAt(@Param("id") Long id, @Param("time") LocalDateTime time);

    @Query("""
        select count(1)
        from Course c
        join c.user u
        where (:email is null or u.email = :email)
    """)
    long findTotalCourses(@Param("email") String email);

    @Query(value = """
            select count(1)
            from Course c
            where c.title = :title and (:id is  null or c.id != :id )
            """)
    Long countExistByTitle(@Param("title") String title, @Param("id") Long id);

    @Query(value = """
            select c
            from Course c
            left join fetch c.sections s
            join fetch c.category ca
            left join fetch ca.parent
            join fetch c.user
            where c.id = :id
            """)
    Optional<Course> findByIdReturnSections(@Param("id") Long courseId);

    @Query("""
            select c
            from Course c
            join fetch c.category ca
            left join fetch ca.parent
            join fetch c.user
            where c.id in :ids
            """)
    List<Course> findAllWithUserAndCategory(@Param("ids") Collection<Long> ids);

    // Review belongs to a module that depends on this one, so it is used by its entity name only.
    @Query("""
            select new com.backend.elearning.course.internal.CourseRating(
                r.course.id, round(avg(r.ratingStar), 1), count(r))
            from Review r
            where r.course.id in :courseIds and r.status = 'PUBLISHED'
            group by r.course.id
            """)
    List<CourseRating> findRatings(@Param("courseIds") Collection<Long> courseIds);

    @Query(value = """
            select c
            from Course c
            left join fetch c.sections s
            join fetch c.category ca
            left join fetch ca.parent
            where ca.id = :id
            """)
    List<Course> findByCategoryId(@Param("id") Integer categoryId);

    @Query(value = """
            select c
            from Course c
            left join fetch c.sections s
            join fetch c.category ca
            left join fetch ca.parent
            where ca.id = :id and c.status = 'PUBLISHED'
            """)
    List<Course> findByCategoryIdWithStatus(@Param("id") Integer categoryId);

    @Query(value = """
            select c
            from Course c
            join c.user u
            left join fetch c.sections s
            join fetch c.category ca
            left join fetch ca.parent
            where u.id = :userId
            """)
    List<Course> findByUserIdReturnSections(@Param("userId") Long userId);

    @Query(value = """
            select c
            from Course c
            join fetch c.category cat
            left join fetch cat.parent
            where c.slug = :slug
            """)
    Optional<Course> findBySlugReturnSections(@Param("slug") String slug);

    @Query(value = """
            select c
            from Course c
            join fetch c.category cat
            left join fetch cat.parent
            join fetch c.user u
            where (:email is null or u.email = :email)
            and (COALESCE(:keyword, '') = '' OR LOWER(c.title) LIKE LOWER(CONCAT('%', :keyword, '%')))
            and (:editedSinceReview = false
                or (c.status = 'PUBLISHED'
                    and c.contentUpdatedAt is not null
                    and (c.reviewedAt is null or c.contentUpdatedAt > c.reviewedAt)))
            """)
    Page<Course> findAllCustomByRole(
            Pageable pageable,
            @Param("email") String email,
            @Param("keyword") String keyword,
            @Param("editedSinceReview") boolean editedSinceReview);

    @Query(value = """
            select c
            from Course c
            join fetch c.category cat
            left join fetch cat.parent
            join fetch c.user u
            where (:email is null or u.email = :email)
            and c.status = :status
            and (COALESCE(:keyword, '') = '' OR LOWER(c.title) LIKE LOWER(CONCAT('%', :keyword, '%')))
            and (:editedSinceReview = false
                or (c.status = 'PUBLISHED'
                    and c.contentUpdatedAt is not null
                    and (c.reviewedAt is null or c.contentUpdatedAt > c.reviewedAt)))
            """)
    Page<Course> findAllCustomByRoleAndStatus(
            Pageable pageable,
            @Param("email") String email,
            @Param("keyword") String keyword,
            @Param("status") CourseStatus status,
            @Param("editedSinceReview") boolean editedSinceReview);

    @Query(value = """
            select c
            from Course c
            join fetch c.category cat
            left join fetch cat.parent
            join fetch c.user u
            where c.title like %:title%
            """)
    Page<Course> findAllCustom(Pageable pageable, @Param("title") String title);

    @Query(value = """
    select c
    from Course c
    join fetch c.category cat
    left join fetch cat.parent p
    join fetch c.user u
    where (:level IS NULL or c.level in :level)
      and (:free IS NULL or c.free in :free)
      and (:categoryName IS NULL or cat.name = :categoryName or p.name = :categoryName)
      and (:ratingStar IS NULL or coalesce((
           select avg(r.ratingStar)
           from Review r
           where r.course.id = c.id
      ), 0) >= :ratingStar)
      and c.status = 'PUBLISHED'
    """, countQuery = """
    select count(c)
    from Course c
    join c.category cat
    left join cat.parent p
    join c.user u
    where (:level IS NULL or c.level in :level)
      and (:free IS NULL or c.free in :free)
      and (:categoryName IS NULL or cat.name = :categoryName or p.name = :categoryName)
      and (:ratingStar IS NULL or coalesce((
           select avg(r.ratingStar)
           from Review r
           where r.course.id = c.id
      ), 0) >= :ratingStar)
      and c.status = 'PUBLISHED'
    """)
    Page<Course> findByMultiQuery(
            Pageable pageable,
            @Param("ratingStar") Float ratingStar,
            @Param("level") String[] level,
            @Param("free") Boolean[] free,
            @Param("categoryName") String categoryName);

    @Query(value = """
        select c
        from Course c
        join fetch c.category cat
        left join fetch cat.parent p
        join fetch c.user u
        where (:level IS NULL or c.level in :level)
        and (:free IS NULL or c.free in :free)
        and (:categoryName IS NULL or cat.name = :categoryName or p.name = :categoryName)
        and (:ratingStar IS NULL or
             (select avg(r.ratingStar)
              from Review r
              join r.course rc
              where rc.id = c.id
              group by rc.id) >= :ratingStar)
        and c.status = 'PUBLISHED'
    """)
    List<Course> findByMultiQuery(
            @Param("ratingStar") Float ratingStar,
            @Param("level") String[] level,
            @Param("free") Boolean[] free,
            @Param("categoryName") String categoryName);

    //    @Query(value = """
    //        select c
    //        from Course c
    //        join fetch c.category cat
    //        left join fetch cat.parent p
    //        join fetch c.user u
    //        left join fetch c.reviews
    //        where LOWER(c.title) LIKE LOWER(CONCAT('%', :title, '%'))
    //        and (:level IS NULL or c.level in :level)
    //        and (:free IS NULL or c.free in :free)
    //        and (:categoryName IS NULL or cat.name = :categoryName or p.name = :categoryName)
    //        and (:ratingStar IS NULL or
    //             (select avg(r.ratingStar)
    //              from Review r
    //              join r.course rc
    //              where rc.id = c.id
    //              group by rc.id) >= :ratingStar)
    //        and c.status = 'PUBLISHED'
    //    """)
    //    Page<Course> findByMultiQueryWithKeyword(Pageable pageable,
    //                                  @Param("title") String title,
    //                                  @Param("ratingStar") Float ratingStar,
    //                                  @Param("level") String[] level,
    //                                  @Param("free") Boolean[] free,
    //                                  @Param("categoryName") String categoryName
    //    );

    @EntityGraph(attributePaths = {"category", "category.parent", "user"})
    @Query(value = """
            SELECT c
            FROM Course c
            JOIN c.category cat
            LEFT JOIN cat.parent p
            JOIN c.user u
            WHERE
              (:title IS NULL OR :title = '' OR LOWER(c.title) LIKE LOWER(CONCAT('%', :title, '%')))
              AND (:levels IS NULL OR c.level IN :levels)
              AND (:freeFlags IS NULL OR c.free IN :freeFlags)
              AND (:categoryName IS NULL OR cat.name = :categoryName OR p.name = :categoryName)
              AND (
                :ratingStar IS NULL OR
                (SELECT COALESCE(ROUND(AVG(r.ratingStar), 1), 0)
                 FROM Review r
                 WHERE r.course = c AND r.status = 'PUBLISHED') >= :ratingStar
              )
              AND c.status = 'PUBLISHED'
            ORDER BY c.createdAt DESC, c.id DESC
            """, countQuery = """
            SELECT COUNT(c)
            FROM Course c
            JOIN c.category cat
            LEFT JOIN cat.parent p
            WHERE
              (:title IS NULL OR :title = '' OR LOWER(c.title) LIKE LOWER(CONCAT('%', :title, '%')))
              AND (:levels IS NULL OR c.level IN :levels)
              AND (:freeFlags IS NULL OR c.free IN :freeFlags)
              AND (:categoryName IS NULL OR cat.name = :categoryName OR p.name = :categoryName)
              AND (
                :ratingStar IS NULL OR
                (SELECT COALESCE(ROUND(AVG(r.ratingStar), 1), 0)
                 FROM Review r
                 WHERE r.course = c AND r.status = 'PUBLISHED') >= :ratingStar
              )
              AND c.status = 'PUBLISHED'
            """)
    Page<Course> findByMultiQueryWithKeyword(
            Pageable pageable,
            @Param("title") String title,
            @Param("ratingStar") Double ratingStar,
            @Param("levels") Collection<ELevel> levels,
            @Param("freeFlags") Collection<Boolean> freeFlags,
            @Param("categoryName") String categoryName);

    @Query("""
            SELECT p
            FROM Course p
            WHERE LOWER(p.title) LIKE LOWER(CONCAT('%', :keyword, '%')) AND p.status = 'PUBLISHED'
            """)
    List<Course> getSuggestionCourse(@Param("keyword") String keyword, Pageable pageable);

    @Query(value = """
        select c
        from Course c
        join fetch c.category cat
        left join fetch cat.parent p
        join fetch c.user u
        where LOWER(c.title) LIKE LOWER(CONCAT('%', :title, '%'))
        and (:level IS NULL or c.level in :level)
        and (:free IS NULL or c.free in :free)
        and (:categoryName IS NULL or cat.name = :categoryName or p.name = :categoryName)
        and (:ratingStar IS NULL or
             (select avg(r.ratingStar)
              from Review r
              join r.course rc
              where rc.id = c.id
              group by rc.id) >= :ratingStar)
        and c.status = 'PUBLISHED'
    """)
    List<Course> findByMultiQueryWithKeyword(
            @Param("title") String title,
            @Param("ratingStar") Float ratingStar,
            @Param("level") String[] level,
            @Param("free") Boolean[] free,
            @Param("categoryName") String categoryName);

    @Query(value = """
        SELECT * FROM course c
        WHERE c.id NOT IN (
            SELECT cp.course_id FROM course_promotion cp
            JOIN promotion p ON cp.promotion_id = p.id AND p.id != :promotionId
            WHERE (NOW() AT TIME ZONE 'UTC' AT TIME ZONE '+07:00') BETWEEN p.start_time AND p.end_time
        )
    """, nativeQuery = true)
    List<Course> findCoursesNotInPromotionToday(@Param("promotionId") Long promotionId);

    Optional<Course> findByTitle(String title);
}
