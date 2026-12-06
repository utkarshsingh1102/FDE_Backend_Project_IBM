package com.bookworm.bookstore.user.service;

import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.dto.UpdateProfileRequest;
import com.bookworm.bookstore.user.dto.UserProfileResponse;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final CurrentUser currentUser;

    public UserService(UserRepository userRepository, CurrentUser currentUser) {
        this.userRepository = userRepository;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse me() {
        return UserProfileResponse.from(load());
    }

    @Transactional
    public UserProfileResponse updateMe(UpdateProfileRequest request) {
        User user = load();
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setPhone(request.phone());
        return UserProfileResponse.from(userRepository.saveAndFlush(user));
    }

    private User load() {
        Long id = currentUser.requireUserId();
        return userRepository.findById(id).orElseThrow(() -> NotFoundException.of("User", id));
    }
}
