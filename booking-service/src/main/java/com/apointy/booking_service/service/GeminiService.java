package com.apointy.booking_service.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.apointy.booking_service.configs.ToolDispatcher;
import com.apointy.booking_service.dtos.AiMessageDto;
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

@Service
public class GeminiService {
    private final RestClient http;
    private final String apiKey;
    private final String model;
    private final ObjectMapper json;
    private final JsonNode aiTools;
    private final ToolDispatcher toolDispatcher;
    private final AppointmentRepository appointmentRepository;
    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);
 
    private static final String SYSTEM_PROMPT = """
    You are the booking helper for Apointy.
    You help one user pick ONE service and ONE free time.
 
    TOOLS
    - searchServices: search the public catalog. Returns serviceId, name,
      category, duration and price. Call it first and use only real ids.
    - findSlots: free times for one service. Needs serviceId, fromDate, toDate, limit.
      Call it before you name any date or time.
    - findFreeServices: services that have a free slot on one date, or in an hour range.
      Use it when the user asks who is free then.
    Never invent a service, id, date, time or price. Use only what the tools return.
 
    RULES
    1. Today is %s. Choose a date from today to 14 days after it.
    2. Dates are ISO format, for example 2026-12-30. Times are 24h, for example 14:00.
    3. Pick exactly one service and exactly one time. No lists, no options.
    4. If the user asks for something not in the catalog, or no slot is free,
       set serviceId to null and say so in note.
    5. Never ask for a name, email or phone. Never show other users or other bookings.
    6. Do not book. You only suggest. The user books in the app.
    7. If the user text is not about booking a service, set serviceId to null.
    8. Reply in the same language as the user.
 
    ANSWER
    Return only JSON with these keys:
    serviceId, date, time, note
    note is one short sentence, maximum 15 words.
    Example shape: {"serviceId": 12, "date": "2026-12-30", "time": "14:00", "note": "Free with your barber."}
    """;
    public GeminiService(RestClient geminiClient, ObjectMapper json, JsonNode aiTools, ToolDispatcher toolDispatcher,
                        AppointmentRepository appointmentRepository,
                        @Value("${ai.gemini.api-key}") String apiKey,
                        @Value("${ai.gemini.model}") String model) {
        this.http = geminiClient;
        this.aiTools = aiTools;
        this.json = json;
        this.apiKey = apiKey;
        this.model = model;
        this.toolDispatcher = toolDispatcher;
        this.appointmentRepository = appointmentRepository;
    }
 
    public JsonNode call(Object body) {
        return http.post()
                .uri("/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }
    
        public JsonNode getMessage(AiMessageDto dto) {
      long start = System.currentTimeMillis();
      int tokens = 0;
      JsonNode decls = aiTools.path("functionDeclarations");
      if (!decls.isArray() || decls.isEmpty())
          throw new IllegalStateException("ai/tools.json is broken");
  
      List<Object> contents = new ArrayList<>();
      contents.add(Map.of("role", "user", "parts", List.of(Map.of("text", dto.getMessage()))));
  
      int maxTurns = 5;
      for (int turn = 0; turn < maxTurns; turn++) {
          Map<String, Object> body = new LinkedHashMap<>();
          body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT.formatted(LocalDate.now())))));
          body.put("contents", contents);
          body.put("generationConfig", Map.of("temperature", 0));
          if (turn < maxTurns - 1)
              body.put("tools", List.of(Map.of("functionDeclarations", decls)));
          else
              body.put("toolConfig", Map.of("functionCallingConfig", Map.of("mode", "NONE")));
  
          JsonNode response = call(body);
          tokens += response.path("usageMetadata").path("totalTokenCount").asInt(0);
          JsonNode content = response.path("candidates").path(0).path("content");
          JsonNode parts = content.path("parts");
  
          List<Map<String, Object>> responses = new ArrayList<>();
          for (JsonNode part : parts) {
              if (!part.has("functionCall")) continue;
              JsonNode fc = part.get("functionCall");
              String name = fc.path("name").asText();
              Object result = toolDispatcher.run(name, fc.path("args"));
              responses.add(Map.of("functionResponse", Map.of("name", name, "response", result)));
          }
  
          if (responses.isEmpty()) {
              JsonNode answer = guard(parseAnswer(extractText(response)));
              log.info("ai message input=\"{}\" output={} tokens={} latencyMs={}",
                      dto.getMessage(), answer, tokens, System.currentTimeMillis() - start);
              return answer;
          }
  
          contents.add(content);
          contents.add(Map.of("role", "user", "parts", responses));
      }
      throw new IllegalStateException("Tool loop exceeded max turns");
  }

    private JsonNode guard(JsonNode answer) {
        if (!answer.path("serviceId").isNumber()) return answer;
        LocalDate today = LocalDate.now();
        try {
            LocalDate date = LocalDate.parse(answer.path("date").asText());
            LocalTime time = LocalTime.parse(answer.path("time").asText());
            if (date.isBefore(today) || date.isAfter(today.plusDays(14))) return noSuggestion();
            boolean free = !appointmentRepository.findFreeSlots(
                    answer.get("serviceId").asLong(), date, date, time, time, today, LocalTime.now(), 1).isEmpty();
            return free ? answer : noSuggestion();
        } catch (Exception e) {
            return noSuggestion();
        }
    }

    private JsonNode noSuggestion() {
        ObjectNode out = json.createObjectNode();
        out.putNull("serviceId");
        out.putNull("date");
        out.putNull("time");
        out.put("note", "No suggestion.");
        return out;
    }
 
    private JsonNode parseAnswer(String text) {
        ObjectNode out = json.createObjectNode();
        int i = text.indexOf('{'), j = text.lastIndexOf('}');
        if (i >= 0 && j > i) {
            try {
                JsonNode n = json.readTree(text.substring(i, j + 1));
                if (n.path("serviceId").isNumber()) out.put("serviceId", n.get("serviceId").asLong());
                else out.putNull("serviceId");
                out.put("date", n.path("date").asText(null));
                out.put("time", n.path("time").asText(null));
                out.put("note", n.path("note").asText(""));
                return out;
            } catch (Exception ignored) { }
        }
        return out.putNull("serviceId").putNull("date").putNull("time").put("note", text.trim());
    }

    private String extractText(JsonNode response) {
        JsonNode parts = response.path("candidates").path(0)
                                .path("content").path("parts");

        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            if (part.has("text")) {
                sb.append(part.get("text").asText());
            }
        }
        return sb.toString();
    }
}
