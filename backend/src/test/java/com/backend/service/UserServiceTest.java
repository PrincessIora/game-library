package com.backend.service;

import com.backend.entity.User;
import com.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository repo;

    @Mock
    private PasswordEncoder encoder;

    @InjectMocks
    private UserService userService;

    private User user(int id, String username) {
        User u = new User(username, "secret");
        u.setId(id);
        return u;
    }

    @Test
    void getUserById_returnsNullWhenMissing() {
        when(repo.findById(99)).thenReturn(Optional.empty());

        assertThat(userService.getUserById(99)).isNull();
    }

    @Test
    void findByUsername_returnsUserWhenPresent() {
        User alice = user(1, "alice");
        when(repo.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(alice));

        assertThat(userService.findByUsername("alice")).isSameAs(alice);
    }

    @Test
    void addUser_encodesPasswordAndSaves() {
        User newUser = new User("bob", "plain");
        when(repo.findByUsernameIgnoreCase("bob")).thenReturn(Optional.empty());
        when(encoder.encode("plain")).thenReturn("hashed");
        when(repo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User saved = userService.addUser(newUser);

        assertThat(saved.getPassword()).isEqualTo("hashed");
        verify(repo).save(newUser);
    }

    @Test
    void addUser_rejectsTakenUsername() {
        when(repo.findByUsernameIgnoreCase("bob")).thenReturn(Optional.of(user(1, "bob")));

        assertThatThrownBy(() -> userService.addUser(new User("bob", "pw")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void updateUser_returnsFalseWhenMissing() {
        when(repo.findById(5)).thenReturn(Optional.empty());

        assertThat(userService.updateUser(5, new User("x", "y"))).isFalse();
    }

    @Test
    void updateUser_changesUsernameAndEncodesNewPassword() {
        User existing = user(1, "alice");
        when(repo.findById(1)).thenReturn(Optional.of(existing));
        when(repo.findByUsernameIgnoreCase("alicia")).thenReturn(Optional.empty());
        when(encoder.encode("newpass")).thenReturn("hashed-new");

        boolean result = userService.updateUser(1, new User("alicia", "newpass"));

        assertThat(result).isTrue();
        assertThat(existing.getUsername()).isEqualTo("alicia");
        assertThat(existing.getPassword()).isEqualTo("hashed-new");
        verify(repo).save(existing);
    }

    @Test
    void updateUser_keepsPasswordWhenBlank() {
        User existing = user(1, "alice");
        when(repo.findById(1)).thenReturn(Optional.of(existing));
        when(repo.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(existing));

        userService.updateUser(1, new User("alice", ""));

        assertThat(existing.getPassword()).isEqualTo("secret");
        verify(encoder, never()).encode(any());
    }

    @Test
    void updateUser_rejectsUsernameTakenByAnotherUser() {
        when(repo.findById(1)).thenReturn(Optional.of(user(1, "alice")));
        when(repo.findByUsernameIgnoreCase("bob")).thenReturn(Optional.of(user(2, "bob")));

        assertThatThrownBy(() -> userService.updateUser(1, new User("bob", "")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void deleteUser_deletesWhenPresent() {
        User existing = user(1, "alice");
        when(repo.findById(1)).thenReturn(Optional.of(existing));

        assertThat(userService.deleteUser(1)).isTrue();
        verify(repo).delete(existing);
    }

    @Test
    void deleteUser_returnsFalseWhenMissing() {
        when(repo.findById(1)).thenReturn(Optional.empty());

        assertThat(userService.deleteUser(1)).isFalse();
        verify(repo, never()).delete(any());
    }
}
