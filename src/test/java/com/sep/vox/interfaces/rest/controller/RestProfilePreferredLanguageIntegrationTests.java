package com.sep.vox.interfaces.rest.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.support.IntegrationTest;

@IntegrationTest
@AutoConfigureTestGrpcTransport
@AutoConfigureMockMvc
class RestProfilePreferredLanguageIntegrationTests {

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private UserContextPort userContextPort;

    private UUID userId;

    @BeforeEach
    void saveActiveUserWithoutLanguage() {
        User user = User.create(UUID.randomUUID() + "@vox.test", null, "Profile Tester", LocalDate.of(2000, 1, 1),
            null, null);
        user.setStatus(UserStatus.ACTIVE);
        userId = userRepository.saveAndFlush(user).getId();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(userId);
    }

    private String savedLanguageColumn() {
        return jdbcTemplate.queryForObject("select preferred_language from users where id = ?", String.class, userId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "vi"})
    @WithMockUser
    @DisplayName("a language saved through REST is read back through GraphQL and stored in the column")
    void language_saved_through_rest_should_be_read_back_through_graphql(String code) {
        assertThat(mvc.patch().uri("/api/v1/profile/preferred-language")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"preferredLanguage\":\"" + code + "\"}").exchange())
            .hasStatusOk().bodyJson().extractingPath("$.data.preferredLanguage").isEqualTo(code);

        assertThat(mvc.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON)
            .content("{\"query\":\"{ profile { preferredLanguage } }\"}").exchange())
            .hasStatusOk().bodyJson().extractingPath("$.data.profile.preferredLanguage").isEqualTo(code);

        assertThat(savedLanguageColumn()).isEqualTo(code);
    }

    @Test
    @WithMockUser
    @DisplayName("the published OpenAPI schema exposes preferredLanguage")
    void openapi_schema_should_expose_preferred_language() {
        assertThat(mvc.get().uri("/v3/api-spec").exchange())
            .hasStatusOk().bodyText().contains("preferredLanguage").contains("/api/v1/profile/preferred-language");
    }

    @Test
    @WithMockUser
    @DisplayName("the GraphQL schema exposes preferredLanguage on User")
    void graphql_introspection_should_expose_preferred_language() {
        assertThat(mvc.post().uri("/graphql").contentType(MediaType.APPLICATION_JSON)
            .content("{\"query\":\"{ __type(name: \\\"User\\\") { fields { name } } }\"}").exchange())
            .hasStatusOk().bodyText().contains("preferredLanguage");
    }
}
