package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.AuthDtos.CreateUserRequest;
import uz.kidstoon.api.dto.AuthDtos.UpdateUserRequest;
import uz.kidstoon.api.dto.AuthDtos.UserDto;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.repository.AppUserRepository;

import java.util.UUID;

@Tag(name = "User Management", description = "Admin user operations, role assignment, and access control")
@RestController
@RequestMapping("/api/v1/users")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STAFF_SUPERADMIN')")
public class AdminUserController {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Operation(summary = "List all studio users with pagination")
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<Page<UserDto>> listUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("displayName"));
        Page<AppUser> users = userRepository.findAll(pageable);
        return ResponseEntity.ok(users.map(this::toUserDto));
    }

    @Operation(summary = "Create a new studio user")
    @PostMapping
    @Transactional
    public ResponseEntity<UserDto> createUser(@Valid @RequestBody CreateUserRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new KidsToonException(ErrorCode.ILLEGAL_STATE_TRANSITION, "User with email already exists");
        }

        AppUser user = AppUser.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .displayName(request.getDisplayName())
                .role(request.getRole())
                .locale(request.getLocale() != null ? request.getLocale() : "uz")
                .active(true)
                .build();

        return ResponseEntity.ok(toUserDto(userRepository.save(user)));
    }

    @Operation(summary = "Update an existing user's role or status")
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<UserDto> updateUser(
            @PathVariable UUID id,
            @RequestBody UpdateUserRequest request
    ) {
        AppUser user = userRepository.findById(id)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found: " + id));

        if (request.getDisplayName() != null) user.setDisplayName(request.getDisplayName());
        if (request.getRole() != null) user.setRole(request.getRole());
        if (request.getActive() != null) user.setActive(request.getActive());
        if (request.getLocale() != null) user.setLocale(request.getLocale());

        return ResponseEntity.ok(toUserDto(userRepository.save(user)));
    }

    private UserDto toUserDto(AppUser user) {
        return UserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .role(user.getRole())
                .locale(user.getLocale())
                .active(user.isActive())
                .build();
    }
}
