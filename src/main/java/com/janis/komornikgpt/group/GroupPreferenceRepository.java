package com.janis.komornikgpt.group;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupPreferenceRepository extends JpaRepository<GroupPreference, Long> {
    List<GroupPreference> findByUserId(Long userId);

    Optional<GroupPreference> findByUserIdAndGroupId(Long userId, Long groupId);
}
