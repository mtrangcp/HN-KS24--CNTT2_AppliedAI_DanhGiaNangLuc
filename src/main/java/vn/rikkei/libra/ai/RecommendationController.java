package vn.rikkei.libra.ai;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RecommendationController {
    private final RecommendationService service;

    RecommendationController(RecommendationService service) {
        this.service = service;
    }

    @PostMapping("/api/ai/recommendations")
    Response recommendations(@Valid @RequestBody Request request) {
        return service.recommend(request.query().strip(), request.limit() == null ? 3 : request.limit());
    }

    record Request(@NotBlank @Size(max = 500) String query, @Min(1) @Max(5) Integer limit) {
        @JsonCreator
        static Request fromJson(@JsonProperty("query") JsonNode query, @JsonProperty("limit") JsonNode limit) {
            String text = query != null && query.isTextual() && !query.textValue().isBlank() ? query.textValue() : null;
            if (limit == null || limit.isNull()) {
                return new Request(text, null);
            }
            // Giá trị sai kiểu được chuyển thành vi phạm @Min để giữ lỗi theo trường.
            int count = limit.isIntegralNumber() && limit.canConvertToInt() ? limit.intValue() : 0;
            return new Request(text, count);
        }
    }
    record Response(String query, List<Item> items, String model) {}
    record Item(long bookId, String title, String author, String reason) {}
}
