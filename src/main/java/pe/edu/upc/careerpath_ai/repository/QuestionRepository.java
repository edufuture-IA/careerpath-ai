package pe.edu.upc.careerpath_ai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.upc.careerpath_ai.model.Question;
import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findAllByOrderByOrderIndexAsc();

    // Una pregunta ya respondida en algun test no se puede borrar (rompe resultados guardados)
    @org.springframework.data.jpa.repository.Query(
            "select count(a) > 0 from Answer a where a.question.id = :id")
    boolean isAnswered(@org.springframework.data.repository.query.Param("id") Long id);
}