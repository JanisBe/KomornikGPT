package com.janis.komornikgpt.group;

import com.janis.komornikgpt.expense.Currency;
import com.janis.komornikgpt.mail.EmailService;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserCreationResult;
import com.janis.komornikgpt.user.UserRepository;
import com.janis.komornikgpt.user.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GroupInvitationTest {
    private final GroupRepository groups = mock(GroupRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final EmailService mail = mock(EmailService.class);
    private final GroupService service = new GroupService(groups, users, userService, mail, mock(com.janis.komornikgpt.expense.ActivityService.class));
    private final User owner = User.builder().id(1L).username("owner").build();
    private final List<Currency> currencies = List.of(Currency.PLN);

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.unauthenticated("owner", ""));
        TransactionSynchronizationManager.initSynchronization();
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(groups.save(any(Group.class))).thenAnswer(call -> {
            Group group = call.getArgument(0);
            group.setId(7L);
            return group;
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void savesMembersWithoutEmailEvenWhenInvitationsAreEnabled() {
        User guest = User.builder().id(2L).name("Gość").build();
        when(userService.createUserWithoutPassword(any())).thenReturn(new UserCreationResult(guest, true, null));

        Group group = service.createGroup(new CreateGroupRequest(
                "Podróż", "", false, Currency.PLN, currencies,
                List.of(new CreateGroupRequest.MemberRequest(null, "Gość", null)), true));

        assertEquals(List.of(guest, owner), group.getUsers());
        sendAfterCommit();
        verifyNoInteractions(mail);
    }

    @Test
    void sendsSetupLinkAfterCommitWhenInvitationsAreEnabled() {
        User guest = User.builder().id(2L).email("guest@example.com").build();
        when(userService.createUserWithoutPassword(any())).thenReturn(new UserCreationResult(guest, true, "setup"));

        service.createGroup(new CreateGroupRequest(
                "Podróż", "", false, Currency.PLN, currencies,
                List.of(new CreateGroupRequest.MemberRequest(null, "Gość", guest.getEmail())), true));

        verifyNoInteractions(mail);
        sendAfterCommit();
        verify(mail).sendGroupInvitationAndSetPasswordEmail(guest.getEmail(), "Podróż", "owner", "setup");
    }

    @Test
    void addsMemberDuringEditWithoutSendingEmailWhenInvitationsAreDisabled() {
        Group group = new Group();
        group.setId(7L);
        group.setCreatedBy(owner);
        group.setUsers(List.of(owner));
        when(groups.lockForChanges(7L)).thenReturn(Optional.of(group));
        User guest = User.builder().id(2L).email("guest@example.com").build();
        when(userService.createUserWithoutPassword(any())).thenReturn(new UserCreationResult(guest, true, "setup"));

        service.updateGroup(7L, new UpdateGroupRequest(
                "Podróż", "", false, Currency.PLN, currencies,
                List.of(new UpdateGroupRequest.MemberRequest(null, "Gość", guest.getEmail())), false));

        assertEquals(List.of(guest, owner), group.getUsers());
        sendAfterCommit();
        verifyNoInteractions(mail);
    }

    private void sendAfterCommit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }
}
