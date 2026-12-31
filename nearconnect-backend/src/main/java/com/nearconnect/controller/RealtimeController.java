package com.nearconnect.controller;

import com.nearconnect.exception.ApiException;
import com.nearconnect.security.JwtService;
import com.nearconnect.service.RealtimeEventService;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/realtime")
public class RealtimeController {

    private final JwtService jwtService;
    private final RealtimeEventService realtimeService;

    public RealtimeController(JwtService jwtService, RealtimeEventService realtimeService) {
        this.jwtService = jwtService;
        this.realtimeService = realtimeService;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam("token") String token) {
        try {
            UUID userId = jwtService.parseAccessToken(token);
            return realtimeService.subscribe(userId);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Invalid access token");
        }
    }
}
