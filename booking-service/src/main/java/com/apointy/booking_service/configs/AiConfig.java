package com.apointy.booking_service.configs;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
public class AiConfig {


    @Bean
    public JsonNode aiTools(ObjectMapper json) throws IOException {
        try (InputStream in = new ClassPathResource("ai/tools.json").getInputStream()) {
            return json.readTree(in);
        }
    }

    @Bean
    public RestClient geminiClient(@Value("${ai.gemini.base-url}") String baseUrl) {
        return RestClient.builder().baseUrl(baseUrl).build();
    }
}
