package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/expenses")
@RequiredArgsConstructor
public class ExpenseNoteRestController {
    private final ExpenseNoteService service;

    private final ExpenseService expenses;

    @PostMapping("/similar")
    public ResponseEntity<Boolean> similar(@RequestBody CreateExpenseRequest request, Principal principal) {
        return ResponseEntity.ok(expenses.similar(request, principal));
    }

    @PostMapping(value = "/with-note", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ExpenseDto> create(@RequestPart CreateExpenseRequest expense, Principal principal,
                                             @RequestParam(defaultValue = "") String body,
                                             @RequestParam(required = false) MultipartFile file) throws IOException {
        return ResponseEntity.ok(ExpenseDto.fromExpense(expenses.createWithNote(expense, principal, body, file)));
    }

    @GetMapping("/{id}/notes")
    public ResponseEntity<List<ExpenseNoteDto>> list(@PathVariable Long id, Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(id, principal.getName()));
    }

    @PostMapping(value = "/{id}/notes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> add(@PathVariable Long id, Principal principal, @RequestParam(defaultValue = "") String body,
                                    @RequestParam(required = false) MultipartFile file) throws IOException {
        service.add(id, principal.getName(), body, file);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/notes/{noteId}/file")
    public ResponseEntity<byte[]> file(@PathVariable Long id, @PathVariable Long noteId, Principal principal) {
        var file = service.download(id, noteId, principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(file.data());
    }

    @DeleteMapping("/{id}/notes/{noteId}")
    public ResponseEntity<Void> remove(@PathVariable Long id, @PathVariable Long noteId, Principal principal) {
        service.remove(id, noteId, principal.getName());
        return ResponseEntity.noContent().build();
    }
}
