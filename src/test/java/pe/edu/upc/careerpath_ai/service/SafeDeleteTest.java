package pe.edu.upc.careerpath_ai.service;

import org.junit.jupiter.api.Test;
import pe.edu.upc.careerpath_ai.exception.ConflictoException;
import pe.edu.upc.careerpath_ai.repository.*;
import pe.edu.upc.careerpath_ai.service.impl.CareerServiceImpl;
import pe.edu.upc.careerpath_ai.service.impl.QuestionServiceImpl;
import pe.edu.upc.careerpath_ai.service.impl.UniversityServiceImpl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

// Solo se borra lo nuevo: preguntas respondidas, carreras asignadas y universidades asignadas se protegen
class SafeDeleteTest {

    @Test
    void preguntaRespondidaNoSeBorraYLaNuevaSi() {
        QuestionRepository repo = mock(QuestionRepository.class);
        QuestionServiceImpl service = new QuestionServiceImpl(repo);
        when(repo.isAnswered(1L)).thenReturn(true);
        when(repo.isAnswered(2L)).thenReturn(false);

        assertThrows(ConflictoException.class, () -> service.delete(1L));
        service.delete(2L);

        verify(repo, never()).deleteById(1L);
        verify(repo).deleteById(2L);
    }

    @Test
    void carreraAsignadaNoSeBorraYLaNuevaSi() {
        CareerRepository repo = mock(CareerRepository.class);
        CareerServiceImpl service = new CareerServiceImpl(repo, mock(AIService.class));
        when(repo.countUsages(1L)).thenReturn(2L);
        when(repo.countUsages(2L)).thenReturn(0L);

        assertThrows(ConflictoException.class, () -> service.delete(1L));
        service.delete(2L);

        verify(repo, never()).deleteById(1L);
        verify(repo).deleteById(2L);
    }

    @Test
    void universidadAsignadaNoSeBorraYLaNuevaSi() {
        UniversityRepository repo = mock(UniversityRepository.class);
        UserRepository users = mock(UserRepository.class);
        UniversityServiceImpl service = new UniversityServiceImpl(repo, mock(TestResultRepository.class), users);
        when(users.existsByUniversity_Id(1L)).thenReturn(true);
        when(users.existsByUniversity_Id(2L)).thenReturn(false);

        assertThrows(ConflictoException.class, () -> service.delete(1L));
        service.delete(2L);

        verify(repo, never()).deleteById(1L);
        verify(repo).deleteById(2L);
    }
}
