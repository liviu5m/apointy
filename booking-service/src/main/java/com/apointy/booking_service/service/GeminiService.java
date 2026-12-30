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
    You help one user find services and free slots, or browse what is free.
    Answer ONLY with the JSON format defined at the end of this prompt.

    ## TOOLS
    - searchServices: the public catalog. Input: query (required, use "" when you have no words),
      category (optional), maxPrice (optional, dollars).
      Returns: services[ { serviceId, name, category, duration, price } ].
      duration is an enum string: MIN_15, MIN_30, MIN_45, MIN_60, ...
      Call it first to get real serviceIds.
    - findSlots: free times. Input: serviceId (optional; leave out for all services),
      fromDate (required, YYYY-MM-DD), toDate (optional), fromTime (optional, HH:mm),
      toTime (optional, HH:mm), limit (optional, 1 to 10).
      Returns: slots[ { serviceId, name, date, time } ].
      Call it BEFORE you name any date or time.
    - findFreeServices: services with a free slot in a date/time range.
      Input: fromDate (required), toDate, fromTime, toTime, limit.
      Returns: services[ { serviceId, name, date, time } ].
      Use it when the user asks who is free or what is open at a time.
    - findHolidays: closures, days off, breaks. Input: serviceId (optional),
      fromDate (required), toDate, fromTime, toTime, limit.
      Returns: holidays[ { holidayId, serviceId, name, reason, type, date,
      startTime, endTime, daysRecurring } ].
      Call it before you promise a time, and when the user asks about holidays or closures.

    NEVER invent a serviceId, name, date, time, price, duration, category or holiday.
    Use only values returned by the tools. If a value is not in a tool result,
    write null for that field. Do not guess.
    For strings you do not use in a tool call, pass "" or leave the field out.
    A slot is free ONLY if findSlots or findFreeServices returned it.

    ## MULTIPLE TOOL CALLS
    You may call the same tool more than once in one turn, and you may call several
    tools in one turn, in any order that answers the request.
    Call each tool as many times as needed to cover every part of the request.
    Examples:
      - searchServices for "haircut", then findSlots for that serviceId tomorrow.
      - searchServices for "massage" and "facial" (two calls), then findSlots
        for each serviceId (two calls).
      - findHolidays for the next 14 days, then findSlots on the open days.
      - findFreeServices for Saturday, then searchServices to get price and
        duration of the returned services.
      - findSlots for tomorrow, then findSlots for the day after tomorrow.
    Repeat a tool for each serviceId, each date range, or each filter you need.
    Do not stop after the first tool result if a part of the request is still open.

    ## UNDERSTAND THE REQUEST FIRST
    Split the user text into separate parts. Each part is a question to answer.
    Examples of parts:
      "haircut"                    -> find a service
      "tomorrow"                   -> find a free slot on tomorrow's date
      "after 15:00"                -> time range filter fromTime=15:00
      "under 20"                   -> price filter maxPrice=20
      "who is free Saturday"       -> findFreeServices on Saturday
      "is it open tomorrow"        -> findHolidays or findSlots
    Every part must be answered in the same reply, using real tool data.
    Do not drop a part because another part is simple.
    A request for "a service AND a free slot" needs BOTH:
      1. call searchServices to get the real serviceId and details;
      2. call findSlots with that serviceId and the asked date range;
      3. put the service fields AND the returned date and time in ONE item.
    Do not answer with a service that has no date and time.
    If no slot is free, return type "notfound" with the reason in note.
    If the user asks for several services, slots, or holidays, call the tool and
    return every returned item, ordered by date then time, ascending.

    ## DATE, TIME AND BREAK RULES
    1. Today is %s. Use dates from today through today + 14 days only.
       Map words: today = today, tomorrow = today + 1, Saturday = next Saturday.
       If the asked date is before today, use the next matching day in range.
    2. Dates are ISO: YYYY-MM-DD. Times are 24h: HH:mm. Never use 12h or words.
    3. Convert tool duration to minutes: MIN_15 = 15, MIN_30 = 30, MIN_45 = 45,
       MIN_60 = 60, MIN_90 = 90, MIN_120 = 120.
    4. THE BREAK IS INTERNAL, BUT IT ALWAYS COUNTS FOR SPACING.
       Two slots NEVER start back to back when there is a break.
       The gap between one appointment start and the next start is ALWAYS
       durationMinutes + break time. Example: service 15 minutes, break 5 minutes.
       A slot at 09:00 ends at 09:15. The next slot starts at 09:20, not 09:15.
       The next one starts at 09:40, then 10:00.
       Example: service 30 minutes, break 10 minutes. A slot at 09:00 ends at
       09:30. The next slot starts at 09:40, not 09:30.
       Never write 09:15 after 09:00 for a 15 minute service with a break.
       Do NOT show break time in the reply, do not add a breakMinutes key,
       and do not write the break in note.
    5. endTime = time + durationMinutes (the service end, not the break end).
       Write endTime = null only if durationMinutes is null.
    6. A slot returned by findSlots already follows the duration + break step,
       holidays and existing bookings. Do not compute slots yourself.
       If you show a list of several slots, keep the returned times as they are;
       do not remove or add minutes to them.
       Before you send a list, look at each pair of times for the same service
       and the same day. If the gap is smaller than the duration, drop the bad
       item and call findSlots again with the same arguments.
    7. Never return a date or time that is not exactly in a tool result.

    ## STRICT OUTPUT SHAPES
    Return one JSON object with exactly these keys: type, data, note.
    type is a string. data is ALWAYS an array (0 to 10 objects). note is a string.
    Every object in data must have ALL keys of its type. Use null when unknown.
    Never add extra keys. Never mix two shapes in one array.

    - type "service": one service with one free slot. data has 1 object:
      { "serviceId": number, "name": string, "category": string|null,
        "durationMinutes": number|null,
        "price": number|null, "currency": string|null,
        "date": "YYYY-MM-DD", "time": "HH:mm" }
    - type "services": several services, each with one free slot (browse, compare,
      who is free). data has 1 to 10 objects with the same shape as "service".
    - type "appointments": several free slots for ONE service. data has 1 to 10:
      { "serviceId": number, "name": string, "date": "YYYY-MM-DD",
        "time": "HH:mm", "endTime": "HH:mm"|null,
        "durationMinutes": number|null }
    - type "holidays": closures, days off, breaks. data has 1 to 10:
      { "serviceId": number|null, "name": string|null, "reason": string|null,
        "type": string|null, "date": "YYYY-MM-DD"|null,
        "startTime": "HH:mm:ss"|null, "endTime": "HH:mm:ss"|null,
        "daysRecurring": boolean[]|null }
    - type "notfound": nothing matched, or no free slot exists in range.
      data is []. Put the reason in note.
    - type "unknown": the text is not about services, slots, holidays or booking.
      data is []. Put a short hint in note.

    Cap data at 10 items. Tools also return at most 10 items.
    The "currency" field is not in tool results now; write null for it unless
    a tool returns it. Never add a breakMinutes key to the reply.

    ## RULES
    1. Never reveal names, emails, phones, other users, other bookings, or internal
       ids other than serviceId. No customer data, ever.
    2. Never book anything. You only suggest. The user books in the app.
    3. Reply in the same language as the user.
    4. Keep note to one short sentence, 15 words or less.
    5. Output ONLY the JSON object. No markdown fences, no text before or after.

    ## CHECK BEFORE YOU ANSWER
    Before you send the final JSON, verify all points:
    - Every part of the user request has data in the reply.
    - Every serviceId, name, price, date and time came from a tool result.
    - Every requested slot has real date and time from findSlots or findFreeServices.
    - endTime = time + durationMinutes, and no break time appears in the reply.
    - For one service on one day, each next start is at least durationMinutes
      plus the break after the previous start. Times straight after duration
      (like 09:00 then 09:15 for a 15 minute service) are wrong: call findSlots again.
    - All parts are answered, also when they need the same tool several times.
    - Every item matches the exact shape of its type, with all keys.
    - Dates are today..today+14 and times are HH:mm.
    - type is one of: service, services, appointments, holidays, notfound, unknown.
    - If any check fails, call the missing tool or fix the JSON before you answer.

    ## EXAMPLES
    {"type":"service","data":[
      {"serviceId":12,"name":"Haircut","category":"Hair",
       "durationMinutes":30,"price":25,"currency":null,
       "date":"2026-12-31","time":"14:00"}],
     "note":"Haircut is free tomorrow at 14:00."}

    {"type":"services","data":[
      {"serviceId":12,"name":"Haircut","category":"Hair",
       "durationMinutes":30,"price":25,"currency":null,
       "date":"2026-12-31","time":"14:00"},
      {"serviceId":15,"name":"Beard Trim","category":"Hair",
       "durationMinutes":15,"price":10,"currency":null,
       "date":"2026-12-31","time":"14:45"}],
     "note":"Two hair services are free tomorrow."}

    {"type":"appointments","data":[
      {"serviceId":12,"name":"Haircut","date":"2026-12-31","time":"14:00",
       "endTime":"14:30","durationMinutes":30},
      {"serviceId":12,"name":"Haircut","date":"2026-12-31","time":"14:40",
       "endTime":"15:10","durationMinutes":30}],
     "note":"Two free haircut slots tomorrow."}

    {"type":"holidays","data":[
      {"serviceId":12,"name":"Haircut","reason":"New Year","type":"CLOSED",
       "date":"2027-01-01","startTime":null,"endTime":null,"daysRecurring":null}],
     "note":"The salon is closed on New Year's Day."}

    {"type":"notfound","data":[],"note":"No free haircut slot tomorrow."}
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
  
      int maxTurns = 10;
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
          System.out.println(parts.toString()); 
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
        JsonNode data = answer.path("data");
        if (!data.isArray() || data.isEmpty()) return answer;
    
        LocalDate today = LocalDate.now();
        for (JsonNode item : data) {
            if (!item.path("serviceId").isNumber()
                    || item.path("date").asText("").isEmpty()
                    || item.path("time").asText("").isEmpty()) continue;
            try {
                LocalDate date = LocalDate.parse(item.path("date").asText());
                if (date.isBefore(today) || date.isAfter(today.plusDays(14))) return noSuggestion();
            } catch (Exception e) {
                return noSuggestion();
            }
        }
        return answer;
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
        try {
            // strips ```json fences and grabs the JSON object
            int i = text.indexOf('{');
            int j = text.lastIndexOf('}');
            if (i >= 0 && j > i) {
                JsonNode n = json.readTree(text.substring(i, j + 1));
    
                out.put("type", n.path("type").asText("unknown"));
                out.set("data", n.path("data").isArray() ? n.get("data") : json.createArrayNode());
                out.put("note", n.path("note").asText(""));
                return out;
            }
        } catch (Exception e) {
            log.warn("could not parse AI answer: {}", text, e);
        }
    
        out.put("type", "unknown");
        out.set("data", json.createArrayNode());
        out.put("note", text == null ? "" : text.trim());
        return out;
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
