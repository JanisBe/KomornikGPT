package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.exception.ExchangeRateUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NBPExchangeServiceTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NBPExchangeService service = new NBPExchangeService(mock(ExchangeRateRepository.class), builder);
    private final List<LocalDate> dates = new ArrayList<>();

    @Test
    void stopsAfterFiveEmptyResponsesOnConsecutiveDays() {
        server.expect(times(5), request -> dates.add(LocalDate.parse(
                        Path.of(request.getURI().getPath()).getFileName().toString())))
                .andRespond(withSuccess("{\"rates\":[]}", MediaType.APPLICATION_JSON));

        assertThrows(ExchangeRateUnavailableException.class, () -> service.convertToPln(BigDecimal.ONE, Currency.EUR));

        server.verify();
        for (int day = 1; day < 5; day++) {
            assertEquals(dates.getFirst().minusDays(day), dates.get(day));
        }
    }

    @Test
    void usesFirstAvailableRateAfterEmptyBodyMissingRatesAndNotFound() {
        server.expect(anything()).andRespond(withSuccess());
        server.expect(anything()).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(anything()).andRespond(withSuccess("{\"rates\":[{\"mid\":4.25}]}", MediaType.APPLICATION_JSON));

        assertEquals(new BigDecimal("8.50"), service.convertToPln(BigDecimal.TWO, Currency.EUR));
        server.verify();
    }
}
