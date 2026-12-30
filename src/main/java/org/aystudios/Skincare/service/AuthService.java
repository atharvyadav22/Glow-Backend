package org.aystudios.Skincare.service;

import org.aystudios.Skincare.dto.LoginRequestDTO;
import org.aystudios.Skincare.dto.LoginResponseDTO;
import org.aystudios.Skincare.dto.RefreshRequestDTO;
import org.aystudios.Skincare.dto.SignUpRequestDTO;
import org.aystudios.Skincare.dto.SignUpResponseDTO;
import org.aystudios.Skincare.entity.Role;
import org.aystudios.Skincare.entity.UserEntity;
import org.aystudios.Skincare.exception.auth.InvalidTokenException;
import org.aystudios.Skincare.exception.auth.UserAlreadyExistedException;
import org.aystudios.Skincare.repository.UserRepository;
import org.aystudios.Skincare.security.CustomUserDetails;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtTokenService jwtTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtTokenService = jwtTokenService;
    }

    public SignUpResponseDTO signUp(SignUpRequestDTO dto) {
        String email = dto.getEmail();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new UserAlreadyExistedException(email);
        }

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRole(Role.USER);
        UserEntity saved = userRepository.save(user);

        return new SignUpResponseDTO(saved.getEmail(), "User created successfully");
    }

    public LoginResponseDTO login(LoginRequestDTO dto) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getEmail(), dto.getPassword())
        );

        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();

        return new LoginResponseDTO(
                jwtTokenService.generateAccessToken(principal.getId(), principal.getEmail(), principal.getRole()),
                jwtTokenService.generateRefreshToken(principal.getId(), principal.getEmail()),
                jwtTokenService.getAccessTokenExpiry()
        );
    }

    public LoginResponseDTO refreshToken(RefreshRequestDTO dto) {
        Jwt jwt = jwtTokenService.validateRefreshToken(dto.getRefreshToken());
        Long userId = jwtTokenService.extractUserId(jwt);

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(InvalidTokenException::new);

        return new LoginResponseDTO(
                jwtTokenService.generateAccessToken(user.getId(), user.getEmail(), user.getRole().name()),
                jwtTokenService.generateRefreshToken(user.getId(), user.getEmail()),
                jwtTokenService.getAccessTokenExpiry()
        );
    }
}
