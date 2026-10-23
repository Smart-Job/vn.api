package org.backend.file.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.response.ApiResponse;
import org.backend.file.dto.response.FileAccessUrlResponse;
import org.backend.file.dto.response.FileLimitsResponse;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.dto.response.ImagePathResponse;
import org.backend.file.dto.response.ListFileResponse;
import org.backend.file.entity.CommonFile;
import org.backend.file.service.CommonFileService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/files")
@Tag(name = "[Common] [File] APIs", description = "File management endpoints")
public class FileUploadController {

    private final CommonFileService fileService;

    @Operation(summary = "Upload file", description = "Upload file to local server storage")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Successfully uploaded file"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid file"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<FileResponse>> uploadFile(
            @RequestPart("file") MultipartFile file,
            @RequestPart("type") String type) {
        long startedAt = System.nanoTime();
        CommonFile uploadedFile = fileService.uploadFile(file, type);
        ResponseEntity<ApiResponse<FileResponse>> response = ResponseEntity.ok(ApiResponse.success(
                fileService.toFileResponse(uploadedFile),
                "FILE_UPLOAD_SUCCESS"));
        log.info("Upload handler finished fileCount=1 handlerMs={}", elapsedMs(startedAt));
        return response;
    }

    @Operation(summary = "Upload files", description = "Upload multiple files to local server storage")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Successfully uploaded files"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid files"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping(value = "/upload/multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ListFileResponse>> uploadMultipleFiles(
            @RequestPart("files") MultipartFile[] files,
            @RequestPart("type") String type) {
        long startedAt = System.nanoTime();
        ResponseEntity<ApiResponse<ListFileResponse>> response = ResponseEntity.ok(ApiResponse.success(
                fileService.toListFileResponse(fileService.uploadMultipleFiles(files, type)),
                "FILE_UPLOAD_SUCCESS"));
        log.info("Upload handler finished fileCount={} handlerMs={}", files.length, elapsedMs(startedAt));
        return response;
    }

    @Operation(summary = "Get file metadata", description = "Get uploaded file metadata by ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FileResponse>> getFile(@PathVariable Long id) {
        CommonFile file = fileService.getById(id);
        fileService.ensureDownloadAllowed(file);
        return ResponseEntity.ok(ApiResponse.success(
                fileService.toFileResponse(file),
                "FILE_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Download file", description = "Download or inline-render a file from local server storage")
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable Long id,
            @RequestParam(value = "download", defaultValue = "false") boolean download) {
        CommonFile file = fileService.getById(id);
        fileService.ensureDownloadAllowed(file);
        Resource resource = fileService.loadAsResource(file);
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.getFileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(resolveMediaType(file.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }

    @Operation(summary = "Retrieve image by name", description = "Retrieve image path by original file name")
    @GetMapping("/images/{imageName}")
    public ResponseEntity<ApiResponse<ImagePathResponse>> retrieveImageByName(@PathVariable String imageName) {
        return ResponseEntity.ok(ApiResponse.success(
                ImagePathResponse.builder()
                        .filePath(fileService.retrieveImagePathByName(imageName))
                        .build(),
                "FILE_DETAIL_SUCCESS"));
    }

    @Operation(summary = "Get local file access URL", description = "Return the local API URL for a stored file")
    @GetMapping("/presigned")
    public ResponseEntity<ApiResponse<FileAccessUrlResponse>> getAccessUrl(
            @RequestParam("key") String filePath,
            @RequestParam(value = "expiresIn", required = false) Integer expiresInSeconds,
            @RequestParam(value = "download", required = false, defaultValue = "false") boolean download,
            @RequestParam(value = "fileName", required = false) String fileName) {
        return ResponseEntity.ok(ApiResponse.success(
                FileAccessUrlResponse.builder()
                        .url(fileService.generateAccessUrl(filePath, expiresInSeconds, download, fileName))
                        .build(),
                "FILE_ACCESS_URL_SUCCESS"));
    }

    @Operation(summary = "Get file upload limits", description = "Get local file upload limits and allowed extensions")
    @GetMapping("/limits")
    public ResponseEntity<ApiResponse<FileLimitsResponse>> getLimits() {
        return ResponseEntity.ok(ApiResponse.success(fileService.getLimits(), "FILE_LIMITS_SUCCESS"));
    }

    private MediaType resolveMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException exception) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private long elapsedMs(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
