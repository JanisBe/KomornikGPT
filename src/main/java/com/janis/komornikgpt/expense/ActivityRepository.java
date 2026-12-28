package com.janis.komornikgpt.expense;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ActivityRepository extends JpaRepository<Activity, Long> {
    List<Activity> findByGroupIdInAndExpenseIdIsNotNull(List<Long> groupIds);

    @Query("""
            select a from Activity a where a.groupId in :ids and a.id < :cursor order by a.id desc
            """)
    List<Activity> recent(@Param("ids") List<Long> ids, @Param("cursor") long cursor, Pageable page);

    @Query("select max(a.id) from Activity a where a.groupId in :ids group by a.groupId")
    List<Long> latestIds(@Param("ids") List<Long> ids);
}
