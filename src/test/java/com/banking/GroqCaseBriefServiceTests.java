package com.banking;

import com.banking.dto.TransactionAnomalyResponse;
import com.banking.services.GroqCaseBriefService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

class GroqCaseBriefServiceTests {

    private static final TransactionAnomalyResponse HIGH_ANOMALY =
            new TransactionAnomalyResponse(
                    12L,
                    "transaction-ref",
                    4821L,
                    "HIGH",
                    "****4821",
                    600.0,
                    null,
                    87,
                    "Transaction requires administrator review",
                    List.of("Transaction is at least 50% of the account balance"),
                    "PENDING_REVIEW",
                    null,
                    null
            );

    @Test
    void returnsDeterministicTwoSentenceFallbackWithoutApiKey() {
        GroqCaseBriefService service = new GroqCaseBriefService(
                new JsonMapper(),
                "",
                "openai/gpt-oss-120b"
        );

        var brief = service.generate(HIGH_ANOMALY, List.of());

        assertThat(brief.fallback()).isTrue();
        assertThat(brief.recommendedAction()).isEqualTo("Freeze");
        assertThat(brief.summary().split("\\. ")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503})
    void returnsFallbackForRateLimitAndServerErrors(int statusCode) throws Exception {
        HttpClient httpClient = mockHttpClient(statusCode, "{\"error\":\"unavailable\"}");
        GroqCaseBriefService service = service(httpClient);

        var brief = service.generate(HIGH_ANOMALY, List.of());

        assertFallback(brief);
        verify(httpClient).send(any(HttpRequest.class), any());
    }

    @Test
    void parsesSuccessfulGroqResponse() throws Exception {
        String body = """
                {"choices":[{"message":{"content":"{\\"summary\\":\\"The transfer was unusually large. Recent activity shows repeated transfers.\\",\\"recommendedAction\\":\\"Approve\\"}"}}]}
                """;
        GroqCaseBriefService service = service(mockHttpClient(200, body));

        var brief = service.generate(HIGH_ANOMALY, List.of());

        assertThat(brief.fallback()).isFalse();
        assertThat(brief.recommendedAction()).isEqualTo("Approve");
        assertThat(brief.summary()).contains("unusually large");
    }

    @Test
    void returnsFallbackWhenGroqTimesOut() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.send(
                any(HttpRequest.class),
                org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()
        )).thenThrow(new HttpTimeoutException("request timed out"));
        GroqCaseBriefService service = service(httpClient);

        assertFallback(service.generate(HIGH_ANOMALY, List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "not-json",
            "{\"choices\":[]}",
            "{\"choices\":[{\"message\":{\"content\":\"\"}}]}"
    })
    void returnsFallbackForMalformedOrEmptyGroqContent(String responseBody) throws Exception {
        GroqCaseBriefService service = service(mockHttpClient(200, responseBody));

        var brief = service.generate(HIGH_ANOMALY, List.of());

        assertFallback(brief);
    }

    private GroqCaseBriefService service(HttpClient httpClient) {
        return new GroqCaseBriefService(
                new JsonMapper(),
                "test-api-key",
                "openai/gpt-oss-120b",
                httpClient
        );
    }

    @SuppressWarnings("unchecked")
    private HttpClient mockHttpClient(int statusCode, String body) throws IOException, InterruptedException {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        when(response.body()).thenReturn(body);
        when(httpClient.send(
                any(HttpRequest.class),
                org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()
        )).thenReturn(response);
        return httpClient;
    }

    private void assertFallback(com.banking.dto.CaseBriefResponse brief) {
        assertThat(brief.fallback()).isTrue();
        assertThat(brief.summary()).isNotBlank();
        assertThat(brief.recommendedAction()).isIn("Approve", "Freeze");
    }
}
