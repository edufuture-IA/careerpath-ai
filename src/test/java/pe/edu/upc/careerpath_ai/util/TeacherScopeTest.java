package pe.edu.upc.careerpath_ai.util;

import org.junit.jupiter.api.Test;
import pe.edu.upc.careerpath_ai.model.Institution;
import pe.edu.upc.careerpath_ai.model.User;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Un docente solo ve alumnos de su institución
class TeacherScopeTest {

    private User of(Long institutionId) {
        return User.builder().institution(institutionId == null ? null : Institution.builder().id(institutionId).build()).build();
    }

    @Test
    void mismaInstitucionSiOtraNo() {
        assertTrue(TeacherScope.canSee(of(1L), of(1L)));
        assertFalse(TeacherScope.canSee(of(1L), of(2L)));
    }

    @Test
    void sinInstitucionNoVeANadie() {
        assertFalse(TeacherScope.canSee(of(null), of(1L)));
        assertFalse(TeacherScope.canSee(of(1L), of(null)));
    }
}
