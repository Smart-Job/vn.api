package org.backend.file.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.file.config.FileStorageProperties;
import org.backend.file.admin.service.AdminFileAccessPolicy;
import org.backend.file.dto.response.FileLimitsResponse;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.dto.response.ListFileResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.repository.CommonFileRepository;
import org.backend.file.service.CommonFileService;
import org.backend.file.service.FileUrlResolver;
import org.backend.file.util.FileUtil;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocalCommonFileServiceImpl implements CommonFileService {

    private static final DateTimeFormatter DATE_PATH_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private final CommonFileRepository fileRepository;
    private final FileStorageProperties fileStorageProperties;
    private final FileUrlResolver fileUrlResolver;
    private final UserService userService;
    private final AdminFileAccessPolicy adminFileAccessPolicy;

    @Override
    @Transactional
    public CommonFile uploadFile(MultipartFile file, String type) {
        long startedAt = System.nanoTime();
        FileType fileType = validateInputFile(file, type);
        long validatedAt = System.nanoTime();
        Long ownerUserId = userService.getCurrentUserLogin().getId();
        long ownerResolvedAt = System.nanoTime();
        StoredFile storedFile = store(file, fileType, ownerUserId);
        long storedAt = System.nanoTime();

        CommonFile commonFile = CommonFile.builder()
                .filePath(storedFile.storagePath())
                .storagePath(storedFile.storagePath())
                .fileName(cleanOriginalFilename(file.getOriginalFilename()))
                .storedFileName(storedFile.storedFileName())
                .contentType(resolveContentType(file))
                .sizeBytes(file.getSize())
                .type(fileType)
                .ownerUserId(ownerUserId)
                .build();

        CommonFile savedFile = fileRepository.save(commonFile);
        savedFile.setFilePath(buildFilePath(savedFile.getId()));
        savedFile = fileRepository.save(savedFile);
        long metadataSavedAt = System.nanoTime();
        log.info("Upload service stages type={} sizeBytes={} validationMs={} ownerLookupMs={} storageMs={} metadataMs={}",
                fileType, file.getSize(), elapsedMs(startedAt, validatedAt),
                elapsedMs(validatedAt, ownerResolvedAt), elapsedMs(ownerResolvedAt, storedAt),
                elapsedMs(storedAt, metadataSavedAt));
        return savedFile;
    }

    @Override
    @Transactional
    public List<CommonFile> uploadMultipleFiles(MultipartFile[] files, String type) {
        validateMultipleFiles(files, type);
        return Arrays.stream(files)
                .map(file -> uploadFile(file, type))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CommonFile getById(Long id) {
        return fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommonFile> getByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return fileRepository.findAllById(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public CommonFile getByFilePath(String filePath) {
        String normalizedFilePath = normalizeLookupPath(filePath);
        return fileRepository.findFirstByFilePath(normalizedFilePath)
                .or(() -> fileRepository.findFirstByStoragePath(normalizedFilePath))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public String retrieveImagePathByName(String fileName) {
        CommonFile file = fileRepository.findFirstByFileName(fileName)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND));
        if (!FileType.isImageFile(file.getType())) {
            throw new BadRequestException(ErrorMessage.FILE_NOT_IMAGE);
        }
        ensureDownloadAllowed(file);
        return fileUrlResolver.toAbsoluteUrl(file.getFilePath());
    }

    @Override
    public FileResponse toFileResponse(CommonFile file) {
        return FileResponse.from(file, fileUrlResolver.toAbsoluteUrl(file == null ? null : file.getFilePath()));
    }

    @Override
    public ListFileResponse toListFileResponse(List<CommonFile> files) {
        List<FileResponse> responses = files == null
                ? List.of()
                : files.stream().map(this::toFileResponse).toList();
        return ListFileResponse.builder().files(responses).build();
    }

    @Override
    public Resource loadAsResource(CommonFile file) {
        try {
            Path filePath = resolveStoragePath(file.getStoragePath());
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND);
            }
            return resource;
        } catch (MalformedURLException exception) {
            throw new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND);
        }
    }

    @Override
    public String generateAccessUrl(String filePath, Integer expiresInSeconds, boolean download, String fileName) {
        CommonFile file = getByFilePath(filePath);
        ensureDownloadAllowed(file);
        String accessUrl = fileUrlResolver.toAbsoluteUrl(buildFilePath(file.getId()));
        return accessUrl + (download ? "?download=true" : "");
    }

    @Override
    public void ensureDownloadAllowed(CommonFile file) {
        if (file.getType() == FileType.RESUME_AVATAR || isPublicImage(file)) {
            return;
        }
        User currentUser = userService.getCurrentUserLogin();
        if (currentUser.getRole() == UserRole.ADMIN) {
            adminFileAccessPolicy.ensureAllowed(currentUser, file);
            return;
        }
        if (file.getOwnerUserId() != null && Objects.equals(currentUser.getId(), file.getOwnerUserId())) {
            return;
        }
        throw new ResourceNotFoundException(ErrorMessage.FILE_NOT_FOUND);
    }

    @Override
    @Transactional
    public void deleteFiles(Set<CommonFile> files) {
        if (files == null || files.isEmpty()) {
            return;
        }

        for (CommonFile file : files) {
            try {
                Files.deleteIfExists(resolveStoragePath(file.getStoragePath()));
            } catch (IOException exception) {
                log.warn("Failed to delete local file {}", file.getStoragePath(), exception);
            }
        }
        fileRepository.deleteAll(files);
    }

    @Override
    public FileLimitsResponse getLimits() {
        return FileLimitsResponse.builder()
                .maxFileSize(fileStorageProperties.getMaxFileSize())
                .maxVideoFileSize(fileStorageProperties.getMaxVideoFileSize())
                .maxTotalFileSize(fileStorageProperties.getMaxTotalFileSize())
                .allowedDocumentExtensions(List.copyOf(fileStorageProperties.getAllowedDocumentExtensions()))
                .allowedImageExtensions(List.copyOf(fileStorageProperties.getAllowedImageExtensions()))
                .allowedBusinessRegistrationExtensions(List.copyOf(fileStorageProperties.getAllowedBusinessRegistrationExtensions()))
                .allowedVideoExtensions(List.copyOf(fileStorageProperties.getAllowedVideoExtensions()))
                .build();
    }

    private FileType validateInputFile(MultipartFile file, String type) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(ErrorMessage.FILE_REQUIRED);
        }

        FileType fileType = FileType.fromString(type);
        if (fileType == null) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }

        String extension = FileUtil.extensionOf(file.getOriginalFilename());
        if (fileType == FileType.RESUME_AVATAR && !Set.of("jpg", "jpeg", "png").contains(extension)) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }
        if (fileType == FileType.RESUME_SOURCE && !Set.of("pdf", "docx").contains(extension)) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }
        boolean isVideo = FileUtil.isVideoExtension(extension, fileStorageProperties.getAllowedVideoExtensions());
        if (fileType == FileType.RESUME_VIDEO && !isVideo) {
            throw new BadRequestException(ErrorMessage.FILE_RESUME_VIDEO_ONLY_ACCEPTS_VIDEO);
        }
        if (isVideo && fileType != FileType.FAQ && fileType != FileType.RESUME_VIDEO) {
            throw new BadRequestException(ErrorMessage.FILE_VIDEO_TYPE_NOT_ALLOWED);
        }

        long maxSize = isVideo ? fileStorageProperties.getMaxVideoFileSize() : fileStorageProperties.getMaxFileSize();
        if (file.getSize() > maxSize) {
            throw new BadRequestException(isVideo ? ErrorMessage.FILE_VIDEO_SIZE_EXCEEDED : ErrorMessage.FILE_SIZE_EXCEEDED);
        }

        if (!FileUtil.isAllowedExtension(
                fileType,
                extension,
                fileStorageProperties.getAllowedDocumentExtensions(),
                fileStorageProperties.getAllowedImageExtensions(),
                fileStorageProperties.getAllowedBusinessRegistrationExtensions(),
                fileStorageProperties.getAllowedVideoExtensions())) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }

        return fileType;
    }

    private void validateMultipleFiles(MultipartFile[] files, String type) {
        if (files == null || files.length == 0) {
            throw new BadRequestException(ErrorMessage.FILE_REQUIRED);
        }

        long totalSize = 0L;
        long videoCount = 0L;
        FileType fileType = FileType.fromString(type);
        for (MultipartFile file : files) {
            FileType validatedFileType = validateInputFile(file, type);
            totalSize += file.getSize();
            if (FileUtil.isVideoExtension(FileUtil.extensionOf(file.getOriginalFilename()), fileStorageProperties.getAllowedVideoExtensions())) {
                videoCount++;
            }
            if (validatedFileType == FileType.FAQ && videoCount > 1) {
                throw new BadRequestException(ErrorMessage.FILE_ONLY_ONE_VIDEO_ALLOWED);
            }
        }

        if (totalSize > fileStorageProperties.getMaxTotalFileSize()) {
            throw new BadRequestException(ErrorMessage.FILE_TOTAL_SIZE_EXCEEDED);
        }
        if (fileType == null) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }
    }

    private StoredFile store(MultipartFile file, FileType fileType, Long ownerUserId) {
        String originalFilename = cleanOriginalFilename(file.getOriginalFilename());
        String extension = FileUtil.extensionOf(originalFilename);
        String storedFileName = UUID.randomUUID() + (extension.isBlank() ? "" : "." + extension);
        String relativeDirectory = fileType.getType() + "/" + LocalDate.now().format(DATE_PATH_FORMATTER) + "/user-" + ownerUserId;
        String storagePath = relativeDirectory + "/" + storedFileName;
        Path target = resolveStoragePath(storagePath);

        try {
            Files.createDirectories(target.getParent());
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return new StoredFile(storagePath, storedFileName);
        } catch (IOException exception) {
            log.error("Failed to store local file {}", originalFilename, exception);
            throw new BadRequestException(ErrorMessage.FILE_UPLOAD_FAILED);
        }
    }

    private Path resolveStoragePath(String storagePath) {
        Path root = Path.of(fileStorageProperties.getRootDir()).toAbsolutePath().normalize();
        Path resolved = root.resolve(storagePath).normalize();
        if (!resolved.startsWith(root)) {
            throw new BadRequestException(ErrorMessage.FILE_PATH_INVALID);
        }
        return resolved;
    }

    private String buildFilePath(Long fileId) {
        return fileUrlResolver.filePathOf(fileId);
    }

    private boolean isPublicImage(CommonFile file) {
        if (file == null || !FileType.isImageFile(file.getType())) {
            return false;
        }
        String contentType = file.getContentType();
        return contentType == null || contentType.isBlank() || contentType.toLowerCase().startsWith("image/");
    }

    private String normalizeLookupPath(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            return filePath;
        }
        String normalizedPath = filePath.trim();
        int queryIndex = normalizedPath.indexOf('?');
        if (queryIndex >= 0) {
            normalizedPath = normalizedPath.substring(0, queryIndex);
        }
        if (normalizedPath.startsWith("http://") || normalizedPath.startsWith("https://")) {
            try {
                normalizedPath = URI.create(normalizedPath).getPath();
            } catch (IllegalArgumentException exception) {
                throw new BadRequestException(ErrorMessage.FILE_PATH_INVALID);
            }
        }
        return normalizedPath;
    }

    private String cleanOriginalFilename(String originalFilename) {
        String cleaned = StringUtils.cleanPath(originalFilename == null ? "file" : originalFilename);
        int slashIndex = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
        if (slashIndex >= 0) {
            cleaned = cleaned.substring(slashIndex + 1);
        }
        cleaned = cleaned.replaceAll("[\\r\\n]", "").trim();
        return cleaned.isBlank() ? "file" : cleaned;
    }

    private String resolveContentType(MultipartFile file) {
        return FileUtil.mediaTypeOf(file)
                .map(MediaType::toString)
                .orElse("application/octet-stream");
    }

    private long elapsedMs(long startedAt, long finishedAt) {
        return TimeUnit.NANOSECONDS.toMillis(finishedAt - startedAt);
    }

    private record StoredFile(String storagePath, String storedFileName) {
    }
}
