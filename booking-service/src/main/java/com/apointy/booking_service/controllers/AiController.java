package com.apointy.booking_service.controllers;
 
import com.apointy.booking_service.dtos.AiMessageDto;
import com.apointy.booking_service.service.GeminiService;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
 
@RestController
@RequestMapping("/api/ai")
@AllArgsConstructor
public class AiController{
  
  GeminiService geminiService;
  
  @PostMapping("/message")
  public ResponseEntity<?> getAiMessage(@Valid @RequestBody AiMessageDto dto) {
    return ResponseEntity.ok(geminiService.getMessage(dto));

  }
}
