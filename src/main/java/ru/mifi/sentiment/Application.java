package ru.mifi.sentiment;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@RestController
public class Application {
    private static final Set<String> POSITIVE = Set.of("hello", "happy", "great", "good", "love", "отлично", "хорошо", "рад");
    private static final Set<String> NEGATIVE = Set.of("bad", "sad", "awful", "hate", "terrible", "плохо", "ужасно", "грустно");
    private final MeterRegistry metrics;

    public Application(MeterRegistry metrics) {
        this.metrics = metrics;
    }

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @GetMapping("/api/sentiment")
    public Map<String, String> classify(@RequestParam String text) {
        if (text.isBlank() || text.length() > 4096) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected 1 to 4096 characters");
        }
        int score = 0;
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
            if (POSITIVE.contains(word)) score++;
            if (NEGATIVE.contains(word)) score--;
        }
        String label = score > 0 ? "positive" : score < 0 ? "negative" : "neutral";
        metrics.counter("sentiment.requests", "result", label).increment();
        return Map.of("sentiment", label);
    }
}
