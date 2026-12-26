package com.backend.elearning.common.setting;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SettingRepository extends JpaRepository<Setting, SettingGroup> {

    // One statement, so two first saves at once cannot violate the primary key.
    @Modifying
    @Query(value = """
            insert into setting (key, value, created_at, updated_at, updated_by)
            values (:key, cast(:value as jsonb), :now, :now, :adminId)
            on conflict (key) do update
            set value = excluded.value, updated_at = excluded.updated_at, updated_by = excluded.updated_by
            """, nativeQuery = true)
    void upsert(
            @Param("key") String key,
            @Param("value") String value,
            @Param("adminId") Long adminId,
            @Param("now") LocalDateTime now);
}
