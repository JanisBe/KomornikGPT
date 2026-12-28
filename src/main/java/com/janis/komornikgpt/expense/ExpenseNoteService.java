package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ExpenseNoteService {
    private final ExpenseNoteRepository notes;
    private final ActivityService activity;
    private final ExpenseRepository expenses;
    private final GroupRepository groups;

    static String detect(byte[] data) {
        if (data.length >= 8) {
            if (data[0] == -1 && data[1] == -40 && data[2] == -1) return "image/jpeg";
            if (Arrays.equals(Arrays.copyOf(data, 8), new byte[]{-119, 80, 78, 71, 13, 10, 26, 10})) return "image/png";
            if (Arrays.equals(Arrays.copyOf(data, 5), new byte[]{37, 80, 68, 70, 45})) return "application/pdf";
        }
        throw new IllegalArgumentException("Wybierz JPG, PNG lub PDF");
    }

    private Access access(Long id, String username, boolean write) {
        User author = activity.viewer(username);
        Long groupId = expenses.groupForExpense(id);
        if (groupId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var group = (write ? groups.lockForChanges(groupId) : groups.findById(groupId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (group.getUsers().stream().noneMatch(u -> author.getId().equals(u.getId()))) {
            throw new AccessDeniedException("Not a member");
        }
        if (write && !expenses.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new Access(groupId, author);
    }

    @Transactional(readOnly = true)
    public List<ExpenseNoteDto> list(Long id, String username) {
        return notes.list(id, access(id, username, false).author().getId());
    }

    @Transactional
    public void add(Long id, String username, String text, MultipartFile file) throws IOException {
        var access = access(id, username, true);
        String body = text.strip();
        if (body.length() > 2000 || (body.isEmpty() && file == null))
            throw new IllegalArgumentException("Niepoprawna treść");
        String name = null;
        String type = null;
        byte[] bytes = null;
        if (file != null) {
            if (file.isEmpty() || file.getSize() > 8 * 1024 * 1024 || notes.countByExpenseIdAndFilenameIsNotNull(id) >= 10) {
                throw new IllegalArgumentException("Limit to 10 plików po 8 MB na wydatek");
            }
            bytes = file.getBytes();
            type = detect(bytes);
            String base = file.getOriginalFilename() == null ? "rachunek" : file.getOriginalFilename();
            base = base.replaceAll("[^a-zA-Z0-9_ -]", "_").strip();
            name = base.substring(0, Math.min(100, base.length())) + "." + type.substring(type.indexOf('/') + 1);
        }
        notes.save(new ExpenseNote(access.groupId(), id, access.author(), body, name, type, bytes));
    }

    @Transactional(readOnly = true)
    public Download download(Long id, Long noteId, String username) {
        access(id, username, false);
        var note = notes.findByIdAndExpenseId(noteId, id).filter(n -> n.getPayload() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Download(note.getFilename(), note.getPayload());
    }

    @Transactional
    public void remove(Long id, Long noteId, String username) {
        var author = access(id, username, true).author();
        var note = notes.findByIdAndExpenseId(noteId, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!author.getId().equals(note.getAuthorId()))
            throw new AccessDeniedException("Only the author can delete a note");
        notes.delete(note);
    }

    private record Access(Long groupId, User author) {
    }

    public record Download(String filename, byte[] data) {
    }
}
