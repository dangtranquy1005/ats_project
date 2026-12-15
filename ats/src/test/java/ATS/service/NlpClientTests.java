package ATS.service;

import ATS.config.NlpClientConfig;
import ATS.config.NlpClientProperties;
import ATS.dto.AnalyzeRequest;
import ATS.enums.DatePrecision;
import ATS.enums.MatchMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * Unit tests cho {@link NlpClient}. HTTP được giả lập bằng
 * {@link MockRestServiceServer}, từ điển kỹ năng là dependency ngoài nên được mock.
 * Mỗi test theo cấu trúc Arrange - Act - Assert và đặt tên
 * TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class NlpClientTests {

    private static final String ENDPOINT = "http://nlp.test/nlp/extract";
    private static final String RESPONSE = """
            {"cvId":10, "skills":[{"skillId":101,"canonical":"Spring Boot","raw":"SpringBoot","matchMethod":"ALIAS"}],
             "experiences":[{"startDate":"2022-01-01","startDatePrecision":"year","isCurrent":true}],
             "educations":[{"field":"Công nghệ thông tin","graduationYear":2021}],
             "warnings":[], "rawNlpResult":"{}", "modelVersion":"ats-nlp-1.0/full"}
            """;
    private static final String OK_RESPONSE = "{\"cvId\":10,\"skills\":[],\"experiences\":[],\"educations\":[]}";

    private MockRestServiceServer server;
    private NlpSkillDictionary dictionary;
    private NlpClient client;
    private final List<AnalyzeRequest.DictionarySkill> skills =
            List.of(new AnalyzeRequest.DictionarySkill(101L, "Spring Boot", List.of("SpringBoot"), "Backend"));

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://nlp.test");
        server = MockRestServiceServer.bindTo(builder).build();
        dictionary = mock(NlpSkillDictionary.class);
        when(dictionary.snapshot()).thenReturn(skills);
        client = new NlpClient(builder.build(), dictionary);
    }

    // ------------------------------------------------------------- request body

    @Test
    void analyze_validRequest_postsUtf8TextWithDictionaryIds() {
        // Arrange
        server.expect(requestTo(ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.rawText").value("Kỹ năng: SpringBoot"))
                .andExpect(jsonPath("$.languageHint").value("auto"))
                .andExpect(jsonPath("$.skillDictionary[0].id").value(101))
                .andExpect(jsonPath("$.skillDictionary[0].aliases[0]").value("SpringBoot"))
                .andExpect(jsonPath("$.processingToken").doesNotExist())
                .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

        // Act
        client.analyze(request());

        // Assert
        server.verify();
    }

    @Test
    void analyze_explicitLanguageHint_isForwardedUnchanged() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.languageHint").value("vi"))
                .andRespond(withSuccess(OK_RESPONSE, MediaType.APPLICATION_JSON));
        AnalyzeRequest request = request();
        request.setLanguageHint("vi");

        // Act
        client.analyze(request);

        // Assert
        server.verify();
    }

    @Test
    void analyze_nullDictionary_readsSnapshotExactlyOnce() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.skillDictionary[0].id").value(101))
                .andRespond(withSuccess(OK_RESPONSE, MediaType.APPLICATION_JSON));

        // Act
        client.analyze(request());

        // Assert
        verify(dictionary, times(1)).snapshot();
        server.verify();
    }

    @Test
    void analyze_explicitEmptyDictionary_doesNotFallBackToDatabase() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.skillDictionary").isEmpty())
                .andRespond(withSuccess(OK_RESPONSE, MediaType.APPLICATION_JSON));
        AnalyzeRequest request = request();
        request.setSkillDictionary(List.of());

        // Act
        var result = client.analyze(request);

        // Assert
        assertTrue(result.getSkills().isEmpty());
        verifyNoInteractions(dictionary);
        server.verify();
    }

    @Test
    void analyze_validRequest_leavesCallerRequestUnmodified() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(OK_RESPONSE, MediaType.APPLICATION_JSON));
        AnalyzeRequest request = request();

        // Act
        client.analyze(request);

        // Assert
        assertNull(request.getSkillDictionary());
        assertNull(request.getLanguageHint());
    }

    // ---------------------------------------------------------------- response

    @Test
    void analyze_typedResponse_mapsEnumsDatesAndPrecisions() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

        // Act
        var result = client.analyze(request());

        // Assert
        assertEquals(MatchMethod.ALIAS, result.getSkills().get(0).matchMethod());
        assertEquals(DatePrecision.YEAR, result.getExperiences().get(0).startDatePrecision());
        assertTrue(result.getExperiences().get(0).current());
        assertEquals(2021, result.getEducations().get(0).graduationYear());
        assertEquals("ats-nlp-1.0/full", result.getModelVersion());
    }

    @Test
    void analyze_processingToken_propagatedOntoResponse() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(OK_RESPONSE, MediaType.APPLICATION_JSON));
        AnalyzeRequest request = request();
        request.setProcessingToken("generation-token");

        // Act
        var result = client.analyze(request);

        // Assert
        assertEquals("generation-token", result.getProcessingToken());
    }

    // ------------------------------------------------------------ HTTP failures

    @ParameterizedTest(name = "[{index}] status={0} retryable")
    @ValueSource(ints = {408, 429, 500, 503})
    void analyze_retryableHttpStatus_throwsRetryableHttpError(int status) {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("private CV text"));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertEquals(NlpClientException.Reason.HTTP_ERROR, error.getReason());
        assertEquals(status, error.getHttpStatus());
        assertTrue(error.isRetryable());
        server.verify();
    }

    @ParameterizedTest(name = "[{index}] status={0} not retryable")
    @ValueSource(ints = {400, 404, 422})
    void analyze_nonRetryableHttpStatus_throwsNonRetryableHttpError(int status) {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("private CV text"));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertEquals(NlpClientException.Reason.HTTP_ERROR, error.getReason());
        assertEquals(status, error.getHttpStatus());
        assertFalse(error.isRetryable());
        server.verify();
    }

    @Test
    void analyze_httpErrorResponse_doesNotLeakCvTextInMessage() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT).body("private CV text"));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertFalse(error.getMessage().contains("private CV text"));
        assertNull(error.getCause());
    }

    @Test
    void analyze_readTimeout_throwsRetryableTimeoutReason() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withException(new SocketTimeoutException("read timeout")));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertEquals(NlpClientException.Reason.TIMEOUT, error.getReason());
        assertTrue(error.isRetryable());
        assertNotNull(error.getCause());
        server.verify();
    }

    @Test
    void analyze_connectionRefused_throwsRetryableConnectionError() {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withException(new ConnectException("refused")));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertEquals(NlpClientException.Reason.CONNECTION_ERROR, error.getReason());
        assertTrue(error.isRetryable());
        server.verify();
    }

    // --------------------------------------------------------- invalid responses

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', value = {
            "empty body              | ''",
            "malformed json          | {bad json",
            "missing result lists    | {}",
            "mismatched cvId         | {\"cvId\":99,\"skills\":[],\"experiences\":[],\"educations\":[]}",
            "skill outside dictionary| {\"cvId\":10,\"skills\":[{\"skillId\":999}],\"experiences\":[],\"educations\":[]}"
    })
    void analyze_malformedOrContractViolatingResponse_throwsNonRetryableInvalidResponse(String scenario,
                                                                                      String response) {
        // Arrange
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request()));

        // Assert
        assertEquals(NlpClientException.Reason.INVALID_RESPONSE, error.getReason(), scenario);
        assertFalse(error.isRetryable());
        server.verify();
    }

    // ----------------------------------------------------------- invalid input

    @ParameterizedTest(name = "[{index}] rawText={0}")
    @CsvSource(nullValues = "NULL", value = {
            "NULL",
            "'   '",
            "BIG"
    })
    void analyze_missingOrOversizedRawText_throwsInvalidRequestBeforeHttp(String marker) {
        // Arrange
        AnalyzeRequest request = request();
        request.setRawText("BIG".equals(marker) ? "x".repeat(200_001) : marker);

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request));

        // Assert
        assertEquals(NlpClientException.Reason.INVALID_REQUEST, error.getReason());
        verifyNoInteractions(dictionary);
        server.verify();
    }

    @ParameterizedTest(name = "[{index}] cvId={0}")
    @ValueSource(longs = {0L, -1L})
    void analyze_nonPositiveCvId_throwsInvalidRequest(long cvId) {
        // Arrange
        AnalyzeRequest request = request();
        request.setCvId(cvId);

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request));

        // Assert
        assertEquals(NlpClientException.Reason.INVALID_REQUEST, error.getReason());
        verifyNoInteractions(dictionary);
    }

    @Test
    void analyze_unsupportedLanguageHint_throwsInvalidRequest() {
        // Arrange
        AnalyzeRequest request = request();
        request.setLanguageHint("fr");

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request));

        // Assert
        assertEquals(NlpClientException.Reason.INVALID_REQUEST, error.getReason());
        verifyNoInteractions(dictionary);
    }

    @Test
    void analyze_nullRequest_throwsInvalidRequest() {
        // Arrange
        AnalyzeRequest request = null;

        // Act
        NlpClientException error = assertThrows(NlpClientException.class, () -> client.analyze(request));

        // Assert
        assertEquals(NlpClientException.Reason.INVALID_REQUEST, error.getReason());
        verifyNoInteractions(dictionary);
    }

    // ------------------------------------------------------------- configuration

    @Test
    void contextWithProjectConfiguration_taoBeanNlpClient_dungTimeoutMacDinh() {
        // Arrange
        ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(NlpClientConfig.class, NlpClient.class)
                .withBean(NlpSkillDictionary.class, () -> dictionary)
                .withPropertyValues("nlp.base-url=http://127.0.0.1:8000");

        // Act
        runner.run(context -> {
            // Assert
            assertNull(context.getStartupFailure());
            assertNotNull(context.getBean(NlpClient.class));
            assertNotNull(context.getBean("nlpRestClient", RestClient.class));
            NlpClientProperties properties = context.getBean(NlpClientProperties.class);
            assertEquals(Duration.ofSeconds(3), properties.connectTimeout());
            assertEquals(Duration.ofSeconds(30), properties.readTimeout());
        });
    }

    @Test
    void nlpClientProperties_zeroConnectTimeout_isRejected() {
        // Arrange
        URI baseUrl = URI.create("http://localhost:8000");

        // Act
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new NlpClientProperties(baseUrl, Duration.ZERO, Duration.ofSeconds(30)));

        // Assert
        assertNotNull(ex.getMessage());
    }

    @Test
    void nlpClientProperties_nonHttpScheme_isRejected() {
        // Arrange
        URI fileUrl = URI.create("file:///tmp/model");

        // Act
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new NlpClientProperties(fileUrl, Duration.ofSeconds(3), Duration.ofSeconds(30)));

        // Assert
        assertNotNull(ex.getMessage());
    }

    // ----------------------------------------------------------------- helpers

    private static AnalyzeRequest request() {
        return new AnalyzeRequest(10L, "Kỹ năng: SpringBoot", "pdf");
    }
}
