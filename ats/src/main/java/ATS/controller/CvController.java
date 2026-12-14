package ATS.controller;

import ATS.dto.CvUploadResult;
import ATS.dto.CvStatusResponse;
import ATS.dto.CvQueueResponse;
import ATS.dto.CvExtractionDetail;
import ATS.enums.CVStatus;
import ATS.service.CvQueryService;
import ATS.service.FileStorageService;
import ATS.service.UploadCleanupWorker;
import ATS.service.CvReviewService;
import ATS.dto.CvReviewRequest;
import ATS.dto.CvReviewResponse;
import ATS.entities.User;
import ATS.security.SecurityUtils;
import ATS.service.CvUploadService;
import ATS.service.PdfTextExtractor;
import ATS.service.UserService;
import ATS.service.CvUploadTransactions;
import ATS.service.CvPdfWorker;
import ATS.service.CvNlpWorker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cvs")
@RequiredArgsConstructor
@Tag(name = "CV Management", description = "Upload and manage CVs")
public class CvController {
    private static final Path TEST_OUTPUT_DIRECTORY = Path.of("target", "cv-extraction");
    
    private final CvUploadService cvUploadService;
    private final PdfTextExtractor pdfTextExtractor;
    private final UserService userService;
    private final CvUploadTransactions transactions;
    private final CvPdfWorker pdfWorker;
    private final CvNlpWorker nlpWorker;
    private final CvQueryService queries;
    private final FileStorageService storage;
    private final UploadCleanupWorker cleanup;
    private final CvReviewService reviews;

    private User currentUser(Authentication authentication) {
        return SecurityUtils.requireUser(authentication, userService);
    }
    
    /**
     * Upload multiple CV files for a job
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('CV_UPLOAD')")
    @Operation(summary = "Upload CVs", description = "Upload multiple PDF CV files for a job")
    public ResponseEntity<List<CvUploadResult>> uploadCvs(
            @RequestParam("jobId") Long jobId,
            @RequestParam("files") List<MultipartFile> files,
            Authentication authentication) {
        
        return ResponseEntity.accepted().body(cvUploadService.uploadCvs(
                jobId, files, SecurityUtils.scopedWriteUserId(currentUser(authentication))));
    }

    @GetMapping("/{id}/status")
    @PreAuthorize("hasAuthority('CV_READ')")
    public CvStatusResponse status(@PathVariable Long id, Authentication authentication) {
        return transactions.getStatus(id, SecurityUtils.scopedReadUserId(currentUser(authentication)));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CV_READ')")
    public CvQueueResponse list(@RequestParam Long jobId, @RequestParam(required = false) CVStatus status,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "10") int size, Authentication auth) {
        return queries.list(jobId, SecurityUtils.scopedReadUserId(currentUser(auth)), status, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CV_READ')")
    public CvExtractionDetail detail(@PathVariable Long id, Authentication auth) {
        return queries.detail(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @GetMapping("/{id}/review")
    @PreAuthorize("hasAuthority('CV_READ')")
    public CvReviewResponse review(@PathVariable Long id, Authentication auth) {
        return reviews.get(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasAuthority('CV_REVIEW')")
    public CvReviewResponse review(@PathVariable Long id, @RequestBody CvReviewRequest request, Authentication auth) {
        return reviews.save(id, SecurityUtils.scopedReadUserId(currentUser(auth)), request);
    }

    @GetMapping(value = "/{id}/file", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('CV_READ')")
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> file(
            @PathVariable Long id, Authentication auth) {
        var file = queries.file(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
        java.io.InputStream input;
        try {
            input = storage.getFile(file.path());
        } catch (FileStorageService.FileStorageException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không tải được PDF gốc, hãy thử lại", e);
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename().replaceAll("[\\r\\n]", "_"), StandardCharsets.UTF_8).build().toString())
                .body(output -> { try (input) { input.transferTo(output); } });
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CV_DELETE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        String path = transactions.deleteCv(id, SecurityUtils.scopedWriteUserId(currentUser(auth)));
        cleanup.delete(path, true);
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("hasAuthority('CV_UPLOAD')")
    public ResponseEntity<CvStatusResponse> retry(@PathVariable Long id, Authentication authentication) {
        CvStatusResponse status = transactions.retry(id, SecurityUtils.scopedWriteUserId(currentUser(authentication)));
        if (Boolean.TRUE.equals(status.getTextExtracted())) {
            nlpWorker.submit(id);
        } else {
            pdfWorker.submit(id);
        }
        return ResponseEntity.accepted().body(status);
    }

    @PostMapping(value = "/extract-test", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize("hasAuthority('CV_UPLOAD')")
    @Operation(summary = "Thử trích văn bản CV từ một file PDF")
    public ResponseEntity<String> extractTest(@RequestPart("file") MultipartFile file) {
        String text;
        try {
            text = pdfTextExtractor.extractText(file);
        } catch (PdfTextExtractor.PdfExtractionException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage(), e);
        }
        if (text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "PDF không có đủ văn bản đọc được");
        }

        String filename = "cv-" + UUID.randomUUID() + ".txt";
        try {
            Files.createDirectories(TEST_OUTPUT_DIRECTORY);
            Files.writeString(TEST_OUTPUT_DIRECTORY.resolve(filename), text, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Không lưu được file văn bản trích xuất", e);
        }
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(text);
    }
}
