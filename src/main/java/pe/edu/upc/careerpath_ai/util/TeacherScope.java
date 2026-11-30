package pe.edu.upc.careerpath_ai.util;

import pe.edu.upc.careerpath_ai.model.User;

/**
 * Un docente solo puede ver alumnos de su propia institución.
 * Si el docente no tiene institución, no ve a ningún alumno.
 */
public final class TeacherScope {

    private TeacherScope() {}

    public static boolean canSee(User teacher, User student) {
        if (teacher == null || student == null) return false;
        if (teacher.getInstitution() == null || student.getInstitution() == null) return false;
        return teacher.getInstitution().getId().equals(student.getInstitution().getId());
    }
}
