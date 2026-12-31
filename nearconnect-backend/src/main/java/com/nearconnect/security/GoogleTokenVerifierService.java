package com.nearconnect.security;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.nearconnect.config.AppProperties;
import com.nearconnect.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Service
public class GoogleTokenVerifierService {

    private static final Logger log = LoggerFactory.getLogger(GoogleTokenVerifierService.class);

    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifierService(AppProperties properties) {
        List<String> clientIds = properties.google() != null && properties.google().clientIds() != null
                ? properties.google().clientIds().stream().filter(s -> !s.isBlank()).toList()
                : List.of();

        GoogleIdTokenVerifier.Builder builder = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance()
        );
        if (clientIds.isEmpty()) {
            log.warn("nearconnect.google.client-ids is empty; audience verification is disabled for dev.");
        } else {
            builder.setAudience(clientIds);
        }
        this.verifier = builder.build();
    }

    public GoogleIdToken.Payload verify(String idTokenString) {
        try {
            GoogleIdToken idToken = verifier.verify(idTokenString);
            if (idToken == null || idToken.getPayload() == null) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_GOOGLE_TOKEN", "Invalid Google ID token");
            }
            return idToken.getPayload();
        } catch (GeneralSecurityException | IOException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "GOOGLE_VERIFY_FAILED", "Could not verify Google token");
        }
    }
}
