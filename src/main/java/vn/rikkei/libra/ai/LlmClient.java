package vn.rikkei.libra.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.rikkei.libra.common.BusinessException;

@Component
class LlmClient {
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final Duration timeout;
    private final HttpClient http;

    LlmClient(ObjectMapper mapper, @Value("${llm.base-url}") String baseUrl,
              @Value("${llm.api-key}") String apiKey, @Value("${llm.model}") String model,
              @Value("${llm.timeout-seconds}") int timeoutSeconds) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.http = HttpClient.newHttpClient();
    }

    String model() {
        return model;
    }

    HttpResponse<String> complete(String system, String user) {
        if (apiKey.isBlank()) {
            throw unavailable();
        }
        try {
            String body = mapper.writeValueAsString(Map.of("model", model, "temperature", 0.2,
                    "messages", List.of(Map.of("role", "system", "content", system),
                            Map.of("role", "user", "content", user))));
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl.replaceFirst("/+$", "") + "/chat/completions"))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            return send(request);
        } catch (IOException | IllegalArgumentException ex) {
            throw unavailable();
        }
    }

    String content(HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw unavailable();
        }
        try {
            var body = mapper.readTree(response.body());
            return body == null ? "" : body.path("choices").path(0).path("message").path("content").asText("");
        } catch (JsonProcessingException ex) {
            return "";
        }
    }

    void waitBeforeRetry(HttpResponse<String> response) {
        String header = response.headers().firstValue("Retry-After").orElse("1");
        long millis;
        try {
            millis = Duration.ofSeconds(Math.min(3, Math.max(0, Long.parseLong(header)))).toMillis();
        } catch (NumberFormatException ex) {
            millis = retryDateDelay(header);
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private long retryDateDelay(String header) {
        try {
            Duration delay = Duration.between(ZonedDateTime.now(),
                    ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME));
            return Math.min(3_000, Math.max(0, delay.toMillis()));
        } catch (DateTimeParseException | ArithmeticException ex) {
            return 1_000;
        }
    }

    private HttpResponse<String> send(HttpRequest request) {
        var pending = http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        try {
            return pending.get(timeout.toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (ExecutionException | TimeoutException ex) {
            pending.cancel(true);
            throw unavailable();
        }
    }

    private BusinessException unavailable() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE",
                "Dịch vụ AI tạm thời không phản hồi");
    }
}
