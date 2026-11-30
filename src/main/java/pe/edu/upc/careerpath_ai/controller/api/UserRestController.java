package pe.edu.upc.careerpath_ai.controller.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import pe.edu.upc.careerpath_ai.dto.DeleteAccountRequest;
import pe.edu.upc.careerpath_ai.dto.UserDTO;
import pe.edu.upc.careerpath_ai.model.Role;
import pe.edu.upc.careerpath_ai.model.User;
import pe.edu.upc.careerpath_ai.service.UserService;
import pe.edu.upc.careerpath_ai.util.TeacherScope;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Consulta de usuarios: solo DOCENTE y ADMIN (ver SecurityConfig). Nunca expone passwords. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserRestController {

    private final UserService userService;

    @GetMapping("/students")
    public List<UserDTO> students(Authentication auth) {
        User caller = caller(auth);
        return userService.findByRole(Role.ESTUDIANTE).stream()
                .filter(s -> caller.getRole() == Role.ADMIN || TeacherScope.canSee(caller, s))
                .map(UserDTO::from).toList();
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteMe(@Valid @RequestBody DeleteAccountRequest req, Authentication auth) {
        userService.deleteAccount(auth.getName(), req.password());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public UserDTO get(@PathVariable Long id, Authentication auth) {
        User caller = caller(auth);
        User target = userService.findById(id);
        // Un docente solo consulta alumnos de su institución
        if (caller.getRole() != Role.ADMIN && !TeacherScope.canSee(caller, target)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes acceso a este usuario");
        }
        return UserDTO.from(target);
    }

    private User caller(Authentication auth) {
        return userService.findByUsername(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
