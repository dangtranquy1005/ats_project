package ATS.service;

import ATS.dto.AnalyzeRequest;
import ATS.dto.JobDraftResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.net.ConnectException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class JobPdfImportServiceTests {

    private static final String ENDPOINT = "http://nlp.test/nlp/extract-job";
    private static final String EXTRACTED_TEXT =
            "Job title: Java Developer\nRequired Java skills. At least two years experience.";

    private PdfTextExtractor pdf;
    private NlpSkillDictionary dictionary;
    private MockRestServiceServer server;
    private JobPdfImportService service;
    private MockMultipartFile file;

    @BeforeEach
    void setUp() {
        pdf = mock(PdfTextExtractor.class);
        dictionary = mock(NlpSkillDictionary.class);
        when(pdf.extractText(any(MultipartFile.class))).thenReturn(EXTRACTED_TEXT);
        when(dictionary.snapshot()).thenReturn(
                List.of(new AnalyzeRequest.DictionarySkill(12L, "Java", List.of(), "Programming")));
        RestClient.Builder builder = RestClient.builder().baseUrl("http://nlp.test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new JobPdfImportService(pdf, dictionary, builder.build());
        file = new MockMultipartFile("file", "job.pdf", "application/pdf", new byte[]{1, 2, 3});
    }

    private void respondWith(String json) {
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private ResponseStatusException analyzeAndExpectFailure(HttpStatus expected) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.analyze(file));
        assertEquals(expected, error.getStatusCode());
        return error;
    }

    // ------------------------------------------------------------------ happy path

    @Test
    void analyze_validDraft_returnsEditableResponse() {
        // Arrange
        respondWith("""
                {"title":"Java Developer","minExperienceYears":2,"educationRequirements":"UNIVERSITY",
                 "requiredSkills":[{"skillId":12,"skillName":"wrong name","mandatory":true,"weight":999,
                                    "sourceText":"Required Java"}],
                 "warnings":[],"experienceSource":"2 years","educationSource":"University"}
                """);

        // Act
        JobDraftResponse draft = service.analyze(file);

        // Assert
        assertEquals("Java Developer", draft.title());
        assertEquals(EXTRACTED_TEXT, draft.description());
        assertEquals(2, draft.minExperienceYears());
        assertEquals("UNIVERSITY", draft.educationRequirements());
        assertEquals("2 years", draft.experienceSource());
        assertEquals("University", draft.educationSource());
        assertTrue(draft.warnings().isEmpty());
        server.verify();
    }

    @Test
    void analyze_draftSkills_usesTrustedDictionaryNameAndEqualWeight() {
        // Arrange
        respondWith("""
                {"requiredSkills":[{"skillId":12,"skillName":"wrong name","mandatory":true,"weight":999,
                                    "sourceText":"Required Java"}],"warnings":[]}
                """);

        // Act
        JobDraftResponse draft = service.analyze(file);

        // Assert
        JobDraftResponse.Skill skill = draft.requiredSkills().get(0);
        assertEquals(12L, skill.skillId());
        assertEquals("Java", skill.skillName());
        assertTrue(skill.mandatory());
        assertEquals(1.0, skill.weight());
        assertEquals("Required Java", skill.sourceText());
    }

    @Test
    void analyze_validPdf_sendsExtractedTextAndDictionarySnapshot() {
        // Arrange
        respondWith("{\"requiredSkills\":[],\"warnings\":[]}");

        // Act
        service.analyze(file);

        // Assert
        server.verify();
        verify(dictionary, times(1)).snapshot();
        verify(pdf, times(1)).extractText(file);
    }

    @Test
    void analyze_filePdfHopLe_guiBodyDayDuRawTextHintVaDictionary() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.rawText").value(EXTRACTED_TEXT))
                .andExpect(jsonPath("$.languageHint").value("auto"))
                .andExpect(jsonPath("$.fileType").value("pdf"))
                .andExpect(jsonPath("$.skillDictionary[0].id").value(12))
                .andExpect(jsonPath("$.skillDictionary[0].canonical").value("Java"))
                .andRespond(withSuccess("{\"requiredSkills\":[],\"warnings\":[]}", MediaType.APPLICATION_JSON));

        // Act
        service.analyze(file);

        // Assert
        server.verify();
    }

    // ------------------------------------------------------------------ invalid NLP payload

    @Test
    void analyze_unknownDictionaryId_returnsBadGateway() {
        // Arrange
        respondWith("{\"requiredSkills\":[{\"skillId\":999,\"mandatory\":true}],\"warnings\":[]}");

        // Act
        ResponseStatusException error = analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);

        // Assert
        assertNotNull(error.getReason());
        assertTrue(error.getReason().contains("không hợp lệ"));
    }

    @Test
    void analyze_duplicateSkillId_returnsBadGateway() {
        // Arrange
        respondWith("""
                {"requiredSkills":[{"skillId":12,"mandatory":true},{"skillId":12,"mandatory":true}],
                 "warnings":[]}
                """);

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_nullSkillEntry_returnsBadGateway() {
        // Arrange
        respondWith("{\"requiredSkills\":[null],\"warnings\":[]}");

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_missingMandatoryFlag_returnsBadGateway() {
        // Arrange
        respondWith("{\"requiredSkills\":[{\"skillId\":12}],\"warnings\":[]}");

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_missingRequiredSkills_returnsBadGateway() {
        // Arrange
        respondWith("{\"title\":\"Java Developer\"}");

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_unknownEducationLevel_returnsBadGateway() {
        // Arrange
        respondWith("""
                {"educationRequirements":"BACHELOR","requiredSkills":[{"skillId":12,"mandatory":true}],
                 "warnings":[]}
                """);

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_negativeExperience_returnsBadGateway() {
        // Arrange
        respondWith("{\"minExperienceYears\":-1,\"requiredSkills\":[],\"warnings\":[]}");

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    // ------------------------------------------------------------------ upstream failures

    @Test
    void analyze_nlpServerError_returnsBadGateway() {
        // Arrange
        server.expect(requestTo(ENDPOINT)).andRespond(withServerError());

        // Act
        ResponseStatusException error = analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);

        // Assert
        assertInstanceOf(ResponseStatusException.class, error);
        assertNotNull(error.getReason());
        assertTrue(error.getReason().contains("chưa trả được kết quả"));
    }

    @Test
    void analyze_malformedNlpJson_returnsBadGateway() {
        // Arrange
        respondWith("not-json");

        // Act / Assert
        analyzeAndExpectFailure(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void analyze_connectionRefused_returnsServiceUnavailable() {
        // Arrange
        server.expect(requestTo(ENDPOINT)).andRespond(request -> {
            throw new ConnectException("down");
        });

        // Act
        ResponseStatusException error = analyzeAndExpectFailure(HttpStatus.SERVICE_UNAVAILABLE);

        // Assert
        assertNotNull(error.getReason());
        assertTrue(error.getReason().toLowerCase().contains("kết nối"));
    }

    // ------------------------------------------------------------------ unreadable input (no NLP call)

    @Test
    void analyze_blankPdfText_returnsUnprocessableWithoutCallingNlp() {
        // Arrange
        when(pdf.extractText(any(MultipartFile.class))).thenReturn("   \n\t ");

        // Act
        ResponseStatusException error = analyzeAndExpectFailure(HttpStatus.UNPROCESSABLE_ENTITY);

        // Assert
        assertTrue(error.getReason().contains("Không đọc được văn bản"));
        verifyNoInteractions(dictionary);
        server.verify();
    }

    @Test
    void analyze_corruptPdf_returnsBadRequestWithoutCallingNlp() {
        // Arrange
        when(pdf.extractText(any(MultipartFile.class))).thenThrow(new PdfTextExtractor.PdfExtractionException("PDF hỏng"));

        // Act
        ResponseStatusException error = analyzeAndExpectFailure(HttpStatus.BAD_REQUEST);

        // Assert
        assertEquals("PDF hỏng", error.getReason());
        verifyNoInteractions(dictionary);
        server.verify();
    }

    @Test
    void analyze_emptyFile_returnsBadRequestWithoutReadingPdf() {
        // Arrange
        MockMultipartFile empty = new MockMultipartFile("file", "job.pdf", "application/pdf", new byte[]{});

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.analyze(empty));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(pdf, dictionary);
        server.verify();
    }

    @Test
    void analyze_nullFile_returnsBadRequest() {
        // Arrange
        MultipartFile file = null;

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.analyze(file));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(pdf, dictionary);
    }

    @Test
    void analyze_fileOverTenMegabytes_returnsBadRequest() {
        // Arrange
        MockMultipartFile oversize = new MockMultipartFile("file", "job.pdf", "application/pdf",
                new byte[10 * 1024 * 1024 + 1]);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.analyze(oversize));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertTrue(error.getReason().contains("10 MB"));
        verifyNoInteractions(pdf, dictionary);
    }

    @Test
    void analyze_oneByteFile_isAcceptedAndForwarded() {
        // Arrange
        MockMultipartFile minimal = new MockMultipartFile("file", "job.pdf", "application/pdf", new byte[]{1});
        respondWith("{\"requiredSkills\":[],\"warnings\":[]}");

        // Act
        JobDraftResponse draft = service.analyze(minimal);

        // Assert
        assertNotNull(draft.requiredSkills());
        server.verify();
    }
}
