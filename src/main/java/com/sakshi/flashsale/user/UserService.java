package com.sakshi.flashsale.user;

import com.sakshi.flashsale.aspect.SensitiveArgs;
import com.sakshi.flashsale.exceptions.BadRequestException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.exceptions.ConflictException;

@Service
@SensitiveArgs
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Called by Spring Security during login to fetch the user by "username" (our email)
    @Override
    public UserDetails loadUserByUsername(String email) {
        return userRepository.findByEmail(normalize(email))
                .orElseThrow(() -> new UsernameNotFoundException("No user with email " + email));
    }

    @Transactional
    public UserDTO signup(SignupRequest request) {
        String email = normalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered");
        }
        // Every signup is a plain USER; admins are promoted separately, never by the client
        UserEntity user = new UserEntity(null, email, passwordEncoder.encode(request.getPassword()),
                request.getName().trim(), Role.USER);
        return UserDTO.from(userRepository.save(user));
    }

    // Admins change other people's roles; changing your own is blocked so the last admin can't lock everyone out
    @Transactional
    public UserDTO changeRole(Long userId, Role newRole, UserEntity actingUser) {
        if (userId.equals(actingUser.getId())) {
            throw new BadRequestException("You cannot change your own role");
        }
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setRole(newRole);      // dirty checking writes the UPDATE at commit, no save() needed
        return UserDTO.from(user);
    }

    private String normalize(String email) {
        return email.trim().toLowerCase();
    }
}