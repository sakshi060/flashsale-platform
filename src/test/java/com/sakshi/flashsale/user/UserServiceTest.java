package com.sakshi.flashsale.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.sakshi.flashsale.exceptions.ConflictException;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @InjectMocks
    private UserService userService;

    @Test
    void signup_hashesPasswordLowercasesEmailAndMakesPlainUser() {
        when(userRepository.existsByEmail("sakshi@test.com")).thenReturn(false);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity user = invocation.getArgument(0);
            assertThat(user.getPasswordHash()).isNotEqualTo("secret123").startsWith("$2a$");
            assertThat(passwordEncoder.matches("secret123", user.getPasswordHash())).isTrue();
            user.setId(1L);
            return user;
        });

        UserDTO result = userService.signup(new SignupRequest("  Sakshi@Test.com ", "secret123", "Sakshi"));

        assertThat(result.getEmail()).isEqualTo("sakshi@test.com");
        assertThat(result.getRole()).isEqualTo(Role.USER);
    }

    @Test
    void signup_whenEmailTaken_throwsConflictAndSavesNothing() {
        when(userRepository.existsByEmail("sakshi@test.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.signup(new SignupRequest("sakshi@test.com", "secret123", "Sakshi")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loadUserByUsername_whenMissing_throwsUsernameNotFound() {
        when(userRepository.findByEmail("nobody@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.loadUserByUsername("nobody@test.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}