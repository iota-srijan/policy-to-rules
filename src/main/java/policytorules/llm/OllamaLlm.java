package policytorules.llm;

import com.fasterxml.jackson.databind.JsonNode;
import policytorules.data.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A local model served by Ollama (POST /api/chat with format=json). */
public class OllamaLlm implements Llm {

    private final String model;
    private final double temperature;
    private final HttpClient http = HttpClient.newHttpClient();

    public OllamaLlm(String model, double temperature) {
        this.model = model;
        this.temperature = temperature;
    }

    @Override
    public String name() {
        return model;
    }

    @Override
    public String chat(List<Message> messages, int seed) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("stream", false);
        body.put("format", "json");
        body.put("messages", messages.stream().map(m -> Map.of("role", m.role(), "content", m.content())).toList());
        body.put("options", Map.of("temperature", temperature, "seed", seed, "num_ctx", 8192));

        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:11434/api/chat"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofMinutes(5))
                .POST(HttpRequest.BodyPublishers.ofString(Json.MAPPER.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Ollama HTTP " + response.statusCode() + ": " + response.body());
        }
        JsonNode root = Json.MAPPER.readTree(response.body());
        return root.path("message").path("content").asText();
    }
}
