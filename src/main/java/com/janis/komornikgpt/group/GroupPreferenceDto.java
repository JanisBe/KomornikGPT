package com.janis.komornikgpt.group;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record GroupPreferenceDto(@NotNull Long groupId, boolean pinned, boolean archived,
                                 @NotNull @Pattern(regexp = "groups|home|flight|restaurant|directions_car|pets|sports_soccer|celebration|work|favorite") String icon,
                                 @NotNull @Pattern(regexp = "teal|blue|orange|rose|violet|green") String color) {
    static GroupPreferenceDto from(GroupPreference p) {
        return new GroupPreferenceDto(p.getGroupId(), p.isPinned(), p.isArchived(), p.getIcon(), p.getColor());
    }
}
