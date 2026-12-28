package com.janis.komornikgpt.group;

import com.janis.komornikgpt.exception.GroupNotFoundException;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
@Tag(name = "Group", description = "Endpointy do zarzÄ…dzania grupami wydatkĂłw")
public class GroupRestController {
    private final GroupService groupService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "Pobierz wszystkie grupy", description = "Zwraca listÄ™ wszystkich dostÄ™pnych grup.")
    public ResponseEntity<List<GroupDto>> getAllGroups() {
        List<GroupDto> groups = groupService.findAll().stream()
                .map(GroupDto::fromGroup)
                .toList();
        return ResponseEntity.ok(groups);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Pobierz grupÄ™ po ID", description = "Zwraca szczegĂłĹ‚y wybranej grupy wraz z listÄ… czĹ‚onkĂłw.")
    public ResponseEntity<GroupDto> getGroupById(@PathVariable Long id, @RequestParam(required = false) String viewToken, Principal principal) {
        Group group = groupService.findById(id);
        if (group.isPublic() && viewToken != null && viewToken.equals(group.getViewToken())) {
            return ResponseEntity.ok(GroupDto.fromGroup(group));
        }
        if (principal != null) {
            Long userId = extractUserId(principal);
            if (group.getUsers().stream().anyMatch(user -> user.getId().equals(userId))) {
                return ResponseEntity.ok(GroupDto.fromGroup(group));
            }
        }

        throw new GroupNotFoundException("Nie znaleziono grupy lub nie masz dostÄ™pu do niej: " + id);
    }

    @PostMapping
    @Operation(summary = "UtwĂłrz nowÄ… grupÄ™", description = "Tworzy nowÄ… grupÄ™ wydatkĂłw na podstawie przekazanych danych.")
    public ResponseEntity<GroupDto> createGroup(@Valid @RequestBody CreateGroupRequest request) {
        Group createdGroup = groupService.createGroup(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GroupDto.fromGroup(createdGroup));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Zaktualizuj grupÄ™", description = "Aktualizuje dane dla grupy o podanym ID.")
    public ResponseEntity<GroupDto> updateGroup(
            @PathVariable Long id,
            @Valid @RequestBody UpdateGroupRequest request) {
        Group updatedGroup = groupService.updateGroup(id, request);
        return ResponseEntity.ok(GroupDto.fromGroup(updatedGroup));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "UsuĹ„ grupÄ™", description = "Usuwa grupÄ™ o podanym ID. Wymaga odpowiednich uprawnieĹ„.")
    public ResponseEntity<Void> deleteGroup(@PathVariable Long id) {
        groupService.deleteGroup(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/my")
    @Operation(summary = "Pobierz moje grupy", description = "Zwraca listÄ™ grup, do ktĂłrych naleĹĽy obecnie zalogowany uĹĽytkownik.")
    public ResponseEntity<List<GroupDto>> getMyGroups() {
        List<GroupDto> groups = groupService.findGroupsForCurrentUser().stream()
                .map(GroupDto::fromGroup)
                .toList();
        return ResponseEntity.ok(groups);
    }

    private Long extractUserId(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken authToken) {
            Object userObj = authToken.getPrincipal();
            if (userObj instanceof User user) {
                return user.getId();
            }
        } else if (principal instanceof OAuth2AuthenticationToken oauthToken) {
            OAuth2User oauthUser = oauthToken.getPrincipal();
            String email = oauthUser.getAttribute("email");
            return userService.findByEmail(email).getId();
        }
        return null;

    }
}
