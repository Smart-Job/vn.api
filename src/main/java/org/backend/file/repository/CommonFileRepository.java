package org.backend.file.repository;

import org.backend.file.entity.CommonFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CommonFileRepository extends JpaRepository<CommonFile, Long> {

    Optional<CommonFile> findFirstByFileName(String fileName);

    Optional<CommonFile> findFirstByFilePath(String filePath);

    Optional<CommonFile> findFirstByStoragePath(String storagePath);
}
