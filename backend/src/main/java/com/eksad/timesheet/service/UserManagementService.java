package com.eksad.timesheet.service;

import com.eksad.timesheet.api.user.CreateUserRequest;
import com.eksad.timesheet.api.user.UpdateUserRequest;
import com.eksad.timesheet.api.user.UserResponse;
import com.eksad.timesheet.persistence.entity.UserEntity;
import com.eksad.timesheet.persistence.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class UserManagementService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserManagementService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }

        UserEntity user = UserEntity.create(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                request.role()
        );
        return UserResponse.from(userRepository.saveAndFlush(user));
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        UserEntity user = userRepository.findById(id)
                .orElseThrow(UserNotFoundException::new);

        String email = request.email() == null ? null : normalizeEmail(request.email());
        if (email != null
                && !email.equals(user.getEmail())
                && userRepository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateEmailException();
        }

        String passwordHash = request.password() == null
                ? null
                : passwordEncoder.encode(request.password());
        user.update(
                request.name() == null ? null : request.name().trim(),
                email,
                passwordHash,
                request.role(),
                request.active()
        );
        return UserResponse.from(userRepository.saveAndFlush(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
