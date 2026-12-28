package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ExpenseNoteServiceTest {
    @Test
    void checksActualFileSignature() {
        assertEquals("application/pdf", ExpenseNoteService.detect("%PDF-1.7".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("image/png", ExpenseNoteService.detect(new byte[]{-119, 80, 78, 71, 13, 10, 26, 10}));
        assertEquals("image/jpeg", ExpenseNoteService.detect(new byte[]{-1, -40, -1, -32, 0, 16, 74, 70}));
        assertThrows(IllegalArgumentException.class,
                () -> ExpenseNoteService.detect("<script>".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void nonMemberCannotReadNotesOrDownloadAttachments() {
        var activity = mock(ActivityService.class);
        var expenses = mock(ExpenseRepository.class);
        var groups = mock(GroupRepository.class);
        var notes = mock(ExpenseNoteRepository.class);
        var service = new ExpenseNoteService(notes, activity, expenses, groups);
        var viewer = mock(User.class);
        when(viewer.getId()).thenReturn(7L);
        when(activity.viewer("viewer")).thenReturn(viewer);
        when(expenses.groupForExpense(2L)).thenReturn(1L);
        var group = new Group();
        group.setUsers(java.util.List.of());
        when(groups.findById(1L)).thenReturn(Optional.of(group));
        assertThrows(AccessDeniedException.class, () -> service.list(2L, "viewer"));
        assertThrows(AccessDeniedException.class, () -> service.download(2L, 3L, "viewer"));
        verifyNoInteractions(notes);
    }
}
