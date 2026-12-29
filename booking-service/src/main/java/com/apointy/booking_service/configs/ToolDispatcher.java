package com.apointy.booking_service.configs;
 
import com.apointy.booking_service.repositories.AppointmentRepository;
import com.apointy.booking_service.repositories.ServiceRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
 
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
 
@Service
@RequiredArgsConstructor
public class ToolDispatcher {
 
    private final ServiceRepository serviceRepository;
    private final AppointmentRepository appointmentRepository;
 
    public Object run(String name, JsonNode args) {
        return switch (name) {
            case "searchServices" -> searchServices(args);
            case "findSlots" -> findSlots(args);
            case "findFreeServices" -> findFreeServices(args);
            default -> Map.of("error", "unknown tool");
        };
    }
 
    private Object searchServices(JsonNode args) {
        List<Map<String, Object>> services = serviceRepository
                .searchAvailableServices(text(args, "query"), text(args, "category"), price(args), PageRequest.of(0, 10))
                .stream()
                .map(s -> Map.<String, Object>of(
                        "serviceId", s.getId(),
                        "name", s.getName(),
                        "category", s.getCategory().getName(),
                        "duration", s.getDuration().name(),
                        "price", s.getPrice()))
                .collect(Collectors.toList());
        return Map.of("services", services);
    }
 
    private Object findSlots(JsonNode args) {
        LocalDate today = LocalDate.now();
        LocalDate from = dateOr(args, "fromDate", today);
        LocalDate to = dateOr(args, "toDate", from);
        if (from.isBefore(today)) from = today;
        if (to.isBefore(from)) to = from;
        if (to.isAfter(from.plusDays(14))) to = from.plusDays(14);
 
        List<Map<String, Object>> slots = appointmentRepository
                .findFreeSlots(
                        longOr(args, "serviceId"),
                        from, to,
                        timeOr(args, "fromTime", LocalTime.MIN),
                        timeOr(args, "toTime", LocalTime.of(23, 59, 59)),
                        today, LocalTime.now(), limit(args))
                .stream()
                .map(r -> Map.<String, Object>of(
                        "serviceId", r[0], "name", r[1], "date", r[2], "time", r[3]))
                .collect(Collectors.toList());
        return Map.of("slots", slots);
    }

    private Object findFreeServices(JsonNode args) {
        LocalDate today = LocalDate.now();
        LocalDate from = dateOr(args, "fromDate", today);
        LocalDate to = dateOr(args, "toDate", from);
        if (from.isBefore(today)) from = today;
        if (to.isBefore(from)) to = from;
        if (to.isAfter(from.plusDays(14))) to = from.plusDays(14);
    
        List<Map<String, Object>> services = appointmentRepository
                .findFreeSlots(null, from, to,
                        timeOr(args, "fromTime", LocalTime.MIN),
                        timeOr(args, "toTime", LocalTime.of(23, 59, 59)),
                        today, LocalTime.now(), limit(args))
                .stream()
                .map(r -> Map.<String, Object>of(
                        "serviceId", r[0], "name", r[1], "date", r[2], "time", r[3]))
                .collect(Collectors.toList());
        return Map.of("services", services);
    }
 
    private String text(JsonNode args, String f) {
        String v = args.path(f).asText("").trim();
        return v.isEmpty() ? null : v;
    }
 
    private Double price(JsonNode args) {
        return args.has("maxPrice") && args.get("maxPrice").isNumber() ? args.get("maxPrice").asDouble() : null;
    }
 
    private Long longOr(JsonNode args, String f) {
        return args.has(f) && args.get(f).isNumber() ? args.get(f).asLong() : null;
    }
 
    private int limit(JsonNode args) {
        long v = args.has("limit") && args.get("limit").isNumber() ? args.get("limit").asLong() : 10;
        return (int) Math.max(1, Math.min(10, v));
    }
 
    private LocalDate dateOr(JsonNode args, String f, LocalDate fallback) {
        try { return LocalDate.parse(args.path(f).asText()); }
        catch (Exception e) { return fallback; }
    }
 
    private LocalTime timeOr(JsonNode args, String f, LocalTime fallback) {
        try { return LocalTime.parse(args.path(f).asText()); }
        catch (Exception e) { return fallback; }
    }
}
