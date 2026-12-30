package org.aystudios.Skincare.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aystudios.Skincare.entity.UserEntity;
import org.aystudios.Skincare.repository.CartRepository;
import org.aystudios.Skincare.repository.FavouritesRepository;
import org.aystudios.Skincare.repository.OrderRepository;
import org.aystudios.Skincare.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private FavouritesRepository favouritesRepository;

    @Autowired
    private OrderRepository orderRepository;

    @BeforeEach
    void setUp() {
        cartRepository.deleteAll();
        favouritesRepository.deleteAll();
        orderRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void signUpReturns201JsonAndNormalizesEmailWithDelegatingPasswordEncoding() throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "email", "  Test.User@Example.COM ",
                "password", "StrongPass123"
        ));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("test.user@example.com"))
                .andExpect(jsonPath("$.message").value("User created successfully"));

        UserEntity saved = userRepository.findByEmail("test.user@example.com").orElseThrow();
        assertTrue(saved.getPassword().startsWith("{bcrypt}"));
    }

    @Test
    void signUpValidatesPasswordLengthAndDuplicateEmail() throws Exception {
        String invalidPassword = objectMapper.writeValueAsString(Map.of(
                "email", "short@example.com",
                "password", "12345"
        ));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPassword))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.password").exists());

        String validUser = objectMapper.writeValueAsString(Map.of(
                "email", "dup@example.com",
                "password", "StrongPass123"
        ));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validUser))
                .andExpect(status().isCreated());

        String uppercaseDup = objectMapper.writeValueAsString(Map.of(
                "email", "DUP@EXAMPLE.COM",
                "password", "StrongPass123"
        ));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uppercaseDup))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USER_ALREADY_EXISTS"));
    }

    @Test
    void loginUnknownEmailAndWrongPasswordReturnIdentical401Responses() throws Exception {
        signUpUser("user@example.com", "StrongPass123");

        String wrongPassword = objectMapper.writeValueAsString(Map.of(
                "email", "user@example.com",
                "password", "WrongPassword123"
        ));
        String unknownEmail = objectMapper.writeValueAsString(Map.of(
                "email", "missing@example.com",
                "password", "StrongPass123"
        ));

        MvcResult wrongPassResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andReturn();

        MvcResult unknownEmailResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownEmail))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andReturn();

        JsonNode wrongJson = objectMapper.readTree(wrongPassResult.getResponse().getContentAsString());
        JsonNode unknownJson = objectMapper.readTree(unknownEmailResult.getResponse().getContentAsString());
        assertEquals(wrongJson.get("code"), unknownJson.get("code"));
        assertEquals(wrongJson.get("message"), unknownJson.get("message"));
    }

    @Test
    void loginAndRefreshTokensWorkEndToEndAndRejectCrossUse() throws Exception {
        signUpUser("alice@example.com", "StrongPass123");

        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", "ALICE@example.com",
                "password", "StrongPass123"
        ));

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(900000))
                .andReturn();

        JsonNode tokens = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();

        // Access token unlocks protected user endpoint
        mockMvc.perform(get("/api/user")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"));

        // Refresh token is rejected on protected endpoint
        mockMvc.perform(get("/api/user")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // Access token is rejected on refresh endpoint
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", accessToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        // Valid refresh token mints fresh access token
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        String newAccessToken = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/user")
                        .header("Authorization", "Bearer " + newAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"));
    }

    private void signUpUser(String email, String password) throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isCreated());
    }
}
