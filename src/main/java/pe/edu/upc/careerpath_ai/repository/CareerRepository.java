package pe.edu.upc.careerpath_ai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.upc.careerpath_ai.model.Career;

public interface CareerRepository extends JpaRepository<Career, Long> {

    // Carrera asignada a alguna universidad o marcada como favorita por algun alumno
    @org.springframework.data.jpa.repository.Query(
            "select (select count(u) from University u join u.careers c where c.id = :id)"
          + " + (select count(f) from Favorite f where f.career.id = :id)"
          + " from Career k where k.id = :id")
    Long countUsages(@org.springframework.data.repository.query.Param("id") Long id);
}