package com.janis.komornikgpt.group;

import com.janis.komornikgpt.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GroupPreferenceService {
    private final GroupPreferenceRepository preferences;
    private final GroupRepository groups;
    private final UserRepository users;

    private Long userId(String username) {
        return users.findByUsername(username).orElseThrow(() -> new AccessDeniedException("Unknown account")).getId();
    }

    public List<GroupPreferenceDto> list(String username) {
        return preferences.findByUserId(userId(username)).stream().map(GroupPreferenceDto::from).toList();
    }

    @Transactional
    public GroupPreferenceDto save(String username, GroupPreferenceDto value) {
        Long user = userId(username);
        Group group = groups.lockForChanges(value.groupId()).orElseThrow(() -> new AccessDeniedException("Unknown group"));
        if (group.getUsers().stream().noneMatch(u -> user.equals(u.getId())))
            throw new AccessDeniedException("Not a member");
        var preference = preferences.findByUserIdAndGroupId(user, group.getId())
                .orElseGet(() -> new GroupPreference(user, group.getId()));
        preference.update(value);
        return GroupPreferenceDto.from(preferences.save(preference));
    }
}
