package org.backend.application.repository;

import org.backend.application.entity.ApplicationNote;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApplicationNoteRepository extends JpaRepository<ApplicationNote, Long> {

    @EntityGraph(attributePaths = {"author"})
    List<ApplicationNote> findByApplication_IdOrderByCreatedAtDescIdDesc(Long applicationId);

    @EntityGraph(attributePaths = {"author"})
    Optional<ApplicationNote> findByIdAndApplication_IdAndAuthor_Id(Long id, Long applicationId, Long authorId);
}
