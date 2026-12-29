package ru.nes.sentiment;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class SentimentController {

    @GetMapping("/sentiment")
    public Map<String, String> sentiment(@RequestParam(defaultValue = "") String text) {
        String lower = text.toLowerCase();
        String result;
        if (lower.contains("hello") || lower.contains("good") || lower.contains("love") || lower.contains("happy")
                || lower.contains("great") || lower.contains("excellent")) {
            result = "positive";
        } else if (lower.contains("bad") || lower.contains("hate") || lower.contains("sad")
                || lower.contains("terrible") || lower.contains("awful")) {
            result = "negative";
        } else {
            result = "neutral";
        }
        return Map.of("sentiment", result);
    }
}