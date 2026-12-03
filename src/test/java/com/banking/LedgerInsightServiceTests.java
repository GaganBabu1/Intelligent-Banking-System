package com.banking;

import com.banking.repository.BankAccountRepository;
import com.banking.repository.TransactionRepository;
import com.banking.services.LedgerInsightService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LedgerInsightServiceTests {

    @Test
    void returnsDeterministicFallbackWhenGroqReturnsServerError() throws Exception {
        BankAccountRepository accountRepository = mock(BankAccountRepository.class);
        TransactionRepository transactionRepository = mock(TransactionRepository.class);
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> groqResponse = mock();
        when(accountRepository.sumDailyTransferUsedForActiveAccounts(7L)).thenReturn(1_000.0);
        when(accountRepository.sumDailyTransferLimitForActiveAccounts(7L)).thenReturn(100_000.0);
        when(transactionRepository.findRecentTransactionsByUserId(any(), any()))
                .thenReturn(List.of());
        when(groqResponse.statusCode()).thenReturn(503);
        when(httpClient.send(
                any(HttpRequest.class),
                org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()
        )).thenReturn(groqResponse);

        LedgerInsightService service = new LedgerInsightService(
                accountRepository,
                transactionRepository,
                new JsonMapper(),
                "test-api-key",
                "openai/gpt-oss-120b",
                httpClient
        );

        var response = service.getInsights(7L);

        assertThat(response.insight()).isNotBlank();
        assertThat(response.aiGenerated()).isFalse();
        assertThat(response.dailyLimitUsagePercent()).isEqualTo(1.0);
    }
}
