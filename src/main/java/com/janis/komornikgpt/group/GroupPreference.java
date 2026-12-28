package com.janis.komornikgpt.group;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "group_preferences")
@Getter
@NoArgsConstructor
public class GroupPreference {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long groupId;
    private Long userId;
    private boolean pinned;
    private boolean archived;
    private String icon;
    private String color;

    GroupPreference(Long userId, Long groupId) {
        this.userId = userId;
        this.groupId = groupId;
    }

    void update(GroupPreferenceDto value) {
        pinned = value.pinned();
        archived = value.archived();
        icon = value.icon();
        color = value.color();
    }
}
