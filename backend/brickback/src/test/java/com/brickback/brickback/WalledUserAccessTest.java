package com.brickback.brickback;

import com.brickback.entity.User;
import com.brickback.repository.UserRepository;
import com.brickback.utils.HashUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WalledUserAccessTest {
    static {
        io.github.cdimascio.dotenv.Dotenv dotenv = io.github.cdimascio.dotenv.Dotenv.load();
        dotenv.entries().forEach(entry ->
                System.setProperty(entry.getKey(), entry.getValue())
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        for (Long userId : createdUserIds) {
            jdbcTemplate.update("delete from profile where id = ?", userId);
            userRepository.deleteById(userId);
        }
        createdUserIds.clear();
    }

    @Test
    void levelZeroUserCanRequestOwnWalledUserId() throws Exception {
        User requester = createUser("walled-own");

        mockMvc.perform(get("/walled")
                        .param("userId", requester.getId().toString())
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isOk());
    }

    @Test
    void levelZeroUserCannotRequestAnotherWalledUserIdFromQueryParameter() throws Exception {
        User requester = createUser("walled-query-requester");
        User otherUser = createUser("walled-query-other");

        mockMvc.perform(get("/walled")
                        .param("userId", otherUser.getId().toString())
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isForbidden());
    }

    @Test
    void levelZeroUserCannotRequestAnotherWalledUserIdFromJsonBody() throws Exception {
        User requester = createUser("walled-body-requester");
        User otherUser = createUser("walled-body-other");

        mockMvc.perform(post("/walled")
                        .contentType("application/json")
                        .content("{\"userId\":" + otherUser.getId() + "}")
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isForbidden());
    }

    @Test
    void levelZeroUserCannotPutAnotherWalledUserIdFromJsonBody() throws Exception {
        User requester = createUser("walled-put-requester");
        User otherUser = createUser("walled-put-other");

        mockMvc.perform(put("/walled")
                        .contentType("application/json")
                        .content("{\"userId\":" + otherUser.getId() + "}")
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isForbidden());
    }

    @Test
    void levelZeroUserCanPutOwnWalledUserIdFromJsonBody() throws Exception {
        User requester = createUser("walled-put-own");

        mockMvc.perform(put("/walled")
                        .contentType("application/json")
                        .content("{\"userId\":" + requester.getId() + "}")
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isOk());
    }

    @Test
    void levelZeroUserCannotDeleteAnotherWalledUserIdFromQueryParameter() throws Exception {
        User requester = createUser("walled-delete-requester");
        User otherUser = createUser("walled-delete-other");

        mockMvc.perform(delete("/walled")
                        .param("userId", otherUser.getId().toString())
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isForbidden());
    }

    @Test
    void levelZeroUserCanDeleteOwnWalledUserIdFromQueryParameter() throws Exception {
        User requester = createUser("walled-delete-own");

        mockMvc.perform(delete("/walled")
                        .param("userId", requester.getId().toString())
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isOk());
    }

    @Test
    void higherLevelUserCanRequestAnotherWalledUserId() throws Exception {
        User requester = createUser("walled-admin-requester");
        User otherUser = createUser("walled-admin-other");
        setProfileLevel(requester, 1);

        mockMvc.perform(get("/walled")
                        .param("userId", otherUser.getId().toString())
                        .with(oidcLoginFor(requester)))
                .andExpect(status().isOk());
    }

    private User createUser(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + "@example.test";

        User user = new User();
        user.setUserId(UUID.randomUUID());
        user.setEncryptedUsername(prefix);
        user.setEncryptedPassword("password");
        user.setEncryptedEmail(email);
        user.setHashedEmail(HashUtils.sha256(email.toLowerCase().trim()));
        user.setLocked(false);
        user.setCreated(LocalDateTime.now());

        User savedUser = userRepository.saveAndFlush(user);
        createdUserIds.add(savedUser.getId());
        return savedUser;
    }

    private void setProfileLevel(User user, int level) {
        jdbcTemplate.update("create table if not exists profile (id integer primary key, level integer not null)");
        jdbcTemplate.update("""
                        insert into profile (id, level) values (?, ?)
                        on conflict (id) do update set level = excluded.level
                        """,
                user.getId(),
                level);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor oidcLoginFor(User user) {
        return oidcLogin()
                .idToken(token -> token
                        .claim("email", user.getEncryptedEmail())
                        .claim("email_verified", true));
    }
}
