package org.backend.file.service;

import org.backend.file.dto.response.FileLimitsResponse;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.dto.response.ListFileResponse;
import org.backend.file.entity.CommonFile;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;

public interface CommonFileService {

    CommonFile uploadFile(MultipartFile file, String type);

    List<CommonFile> uploadMultipleFiles(MultipartFile[] files, String type);

    CommonFile getById(Long id);

    List<CommonFile> getByIds(List<Long> ids);

    CommonFile getByFilePath(String filePath);

    String retrieveImagePathByName(String fileName);

    FileResponse toFileResponse(CommonFile file);

    ListFileResponse toListFileResponse(List<CommonFile> files);

    Resource loadAsResource(CommonFile file);

    void ensureDownloadAllowed(CommonFile file);

    String generateAccessUrl(String filePath, Integer expiresInSeconds, boolean download, String fileName);

    void deleteFiles(Set<CommonFile> files);

    FileLimitsResponse getLimits();
}
