package com.janis.komornikgpt.group;

import com.janis.komornikgpt.expense.ActivityDto;
import com.janis.komornikgpt.expense.ActivityService;
import com.janis.komornikgpt.exception.GroupNotFoundException;
import com.janis.komornikgpt.exception.UserNotFoundException;
import com.janis.komornikgpt.mail.EmailService;
import com.janis.komornikgpt.user.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GroupService {
    public static final String USER_NOT_FOUND = "User not found";
    private final GroupRepository groupRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final EmailService emailService;
    private final ActivityService activity;

    public List<Group> findAll() {
        return groupRepository.findAll();
    }

    public Group findById(Long id) {
        return groupRepository.findById(id)
                .orElseThrow(() -> new GroupNotFoundException("Group not found with id: " + id));
    }

    @Transactional
    public Group createGroup(CreateGroupRequest request) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User creator = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException("Creator not found"));

        Group group = new Group();
        group.setName(request.name());
        group.setDescription(request.description());
        group.setCreatedBy(creator);
        group.setPublic(request.isPublic());
        if (request.isPublic()) {
            group.setViewToken(UUID.randomUUID().toString().substring(0, 8));
        }
        group.setDefaultCurrency(request.defaultCurrency());
        group.setCurrencies(new ArrayList<>(request.currencies()));
        List<User> users = new ArrayList<>();
        List<UserCreationResult> invitations = new ArrayList<>();
        for (CreateGroupRequest.MemberRequest member : request.members()) {
            User user = resolveMember(member.userId(), member.userName(), member.email(), invitations);
            if (!users.contains(user)) {
                users.add(user);
            }
        }

        // Make sure creator is in the group
        if (!users.contains(creator)) {
            users.add(creator);
        }

        group.setUsers(users);
        Group saved = groupRepository.save(group);
        activity.groupChanged(saved, creator, null);
        scheduleInvitations(saved, creator, request.sendInvitationEmail(), invitations);
        return saved;
    }

    @Transactional
    public Group updateGroup(Long id, UpdateGroupRequest request) {
        Group group = groupRepository.lockForChanges(id).orElseThrow(() -> new GroupNotFoundException("Group not found"));
        var before = ActivityDto.group(group);
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User currentUser = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException(USER_NOT_FOUND));

        // Only creator can update the group
        if (!group.getCreatedBy().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Only the creator can update the group");
        }

        if (request.name() != null) {
            group.setName(request.name());
        }
        if (request.defaultCurrency() != null) {
            group.setDefaultCurrency(request.defaultCurrency());
        }
        if (request.currencies() != null) {
            group.setCurrencies(new ArrayList<>(request.currencies()));
        }
        if (request.description() != null) {
            group.setDescription(request.description());
        }
        group.setPublic(request.isPublic());
        if (request.isPublic()) {
            group.setViewToken(UUID.randomUUID().toString().substring(0, 8));
        }
        List<UserCreationResult> invitations = new ArrayList<>();
        if (request.members() != null) {
            List<User> users = new ArrayList<>();
            for (UpdateGroupRequest.MemberRequest member : request.members()) {
                User user = resolveMember(member.userId(), member.userName(), member.email(), invitations);
                if (!users.contains(user)) {
                    users.add(user);
                }
            }

            // Make sure creator stays in the group
            if (!users.contains(group.getCreatedBy())) {
                users.add(group.getCreatedBy());
            }
            invitations.removeIf(invitation -> group.getUsers().contains(invitation.user()));
            group.setUsers(users);
        }

        Group saved = groupRepository.save(group);
        activity.groupChanged(saved, currentUser, before);
        scheduleInvitations(saved, currentUser, request.sendInvitationEmail(), invitations);
        return saved;
    }

    private User resolveMember(Long userId, String name, String email, List<UserCreationResult> invitations) {
        if (userId != null) {
            return userRepository.findById(userId)
                    .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));
        }
        if (name == null || name.isBlank() || name.strip().length() > 50) {
            throw new IllegalArgumentException("Invalid group member name");
        }
        UserCreationResult result = userService.createUserWithoutPassword(
                new CreateUserWithoutPasswordRequest(name.strip(), "", name.strip(), email));
        if (result.user().getEmail() != null &&
                invitations.stream().noneMatch(invitation -> invitation.user().equals(result.user()))) {
            invitations.add(result);
        }
        return result.user();
    }

    private void scheduleInvitations(Group group, User creator, Boolean sendInvitationEmail,
                                     List<UserCreationResult> invitations) {
        if (Boolean.FALSE.equals(sendInvitationEmail) || invitations.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (UserCreationResult invitation : invitations) {
                    if (invitation.isNewUser()) {
                        emailService.sendGroupInvitationAndSetPasswordEmail(invitation.user().getEmail(),
                                group.getName(), creator.getUsername(), invitation.verificationToken());
                    } else {
                        emailService.sendGroupInvitationEmail(invitation.user().getEmail(),
                                group.getName(), creator.getUsername(), group.getId());
                    }
                }
            }
        });
    }

    @Transactional
    public void deleteGroup(Long id) {
        Group group = findById(id);
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User currentUser = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException(USER_NOT_FOUND));

        // Only creator can delete the group
        if (!group.getCreatedBy().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Only the creator can delete the group");
        }

        groupRepository.delete(group);
    }

    public boolean isUserMemberOfGroup(String username, Long groupId) {
        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException("Group not found with id: " + groupId));

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException("User not found with username: " + username));

        return group.getUsers().stream()
                .anyMatch(member -> member.getId().equals(user.getId()));
    }

    public List<Group> findGroupsForCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException(USER_NOT_FOUND));
        return groupRepository.findByUsers_Id(user.getId());
    }

    public boolean checkViewToken(Long groupId, String viewToken) {
        return groupRepository.findById(groupId)
                .map(group -> group.getViewToken().equals(viewToken))
                .orElse(false);
    }
}
