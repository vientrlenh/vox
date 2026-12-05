package com.sep.vox.application.usecase.schoolclassuser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sep.vox.domain.message.SchoolClassUserMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.domain.message.Localizable;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.port.input.command.schoolclassuser.AcceptSchoolClassUserImportCommand;
import com.sep.vox.application.port.input.usecase.schoolclassuser.AcceptSchoolClassUserImportUseCase;
import com.sep.vox.application.port.output.JsonSerializationPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.support.FakeJsonSerializationPort;
import com.sep.vox.domain.model.importfile.ImportSession;
import com.sep.vox.domain.model.importfile.ImportSessionStatus;
import com.sep.vox.domain.model.importfile.ImportType;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.ImportSessionRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

class AcceptSchoolClassUserImportUseCaseTests {

    private ImportSessionRepository importSessionRepository;
    private UserRepository userRepository;
    private SchoolRepository schoolRepository;
    private UserContextPort userContextPort;
    private JsonSerializationPort jsonSerializationPort;
    private SchoolUserRepository schoolUserRepository;
    private AcceptSchoolClassUserImportUseCase useCase;

    @BeforeEach
    void setUp() {
        importSessionRepository = mock(ImportSessionRepository.class);
        userRepository = mock(UserRepository.class);
        schoolRepository = mock(SchoolRepository.class);
        userContextPort = mock(UserContextPort.class);
        jsonSerializationPort = new FakeJsonSerializationPort();
        schoolUserRepository = mock(SchoolUserRepository.class);
        useCase = new AcceptSchoolClassUserImportUseCase(
            importSessionRepository,
            userRepository,
            schoolRepository,
            userContextPort,
            jsonSerializationPort,
            schoolUserRepository
        );
    }

    @Test
    void should_mark_session_as_queued_successfully() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId)).thenReturn(Optional.of(session(sessionId, schoolId)));
        when(importSessionRepository.markQueued(any(), any(), any(), any())).thenReturn(1);

        useCase.execute(command(schoolId, sessionId));

        verify(importSessionRepository).markQueued(eq(sessionId), eq("SCHOOL_CLASS_USER"), any(String.class), any());
    }

    @Test
    void should_throw_when_session_not_found() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_NOT_FOUND.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_FOUND, MessageTestSupport.ENGLISH)).isEqualTo("Import session not found");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_FOUND, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng t\u00ecm th\u1ea5y phi\u00ean nh\u1eadp");
    }

    @Test
    void should_throw_when_session_type_is_not_school_class_user() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId))
            .thenReturn(Optional.of(sessionWithType(sessionId, schoolId, ImportType.SCHOOL_CLASS)));

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_NOT_CLASS_USER_IMPORT.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_CLASS_USER_IMPORT, MessageTestSupport.ENGLISH)).isEqualTo("The import session is not a class user import");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_CLASS_USER_IMPORT, MessageTestSupport.VIETNAMESE)).isEqualTo("Phi\u00ean nh\u1eadp kh\u00f4ng ph\u1ea3i l\u00e0 phi\u00ean nh\u1eadp ng\u01b0\u1eddi d\u00f9ng l\u1edbp");
    }

    @Test
    void should_throw_when_session_belongs_to_different_school() {
        UUID schoolId = UUID.randomUUID();
        UUID otherSchoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId))
            .thenReturn(Optional.of(session(sessionId, otherSchoolId)));

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_DOES_NOT_BELONG_CURRENT.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_DOES_NOT_BELONG_CURRENT, MessageTestSupport.ENGLISH)).isEqualTo("The import session does not belong to the current school");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_DOES_NOT_BELONG_CURRENT, MessageTestSupport.VIETNAMESE)).isEqualTo("Phi\u00ean nh\u1eadp kh\u00f4ng thu\u1ed9c tr\u01b0\u1eddng hi\u1ec7n t\u1ea1i");
    }

    @Test
    void should_expire_and_throw_when_session_is_expired() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId))
            .thenReturn(Optional.of(expiredSession(sessionId, schoolId)));
        when(importSessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_HAS_EXPIRED.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_HAS_EXPIRED, MessageTestSupport.ENGLISH)).isEqualTo("The import session has expired");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_HAS_EXPIRED, MessageTestSupport.VIETNAMESE)).isEqualTo("Phi\u00ean nh\u1eadp \u0111\u00e3 h\u1ebft h\u1ea1n");
        verify(importSessionRepository).save(any(ImportSession.class));
    }

    @Test
    void should_throw_when_session_status_is_not_previewed() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId))
            .thenReturn(Optional.of(sessionWithStatus(sessionId, schoolId, ImportSessionStatus.QUEUED)));

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS_ACCEPTING.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS_ACCEPTING, MessageTestSupport.ENGLISH)).isEqualTo("The import session is not in a state that allows accepting");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS_ACCEPTING, MessageTestSupport.VIETNAMESE)).isEqualTo("Phi\u00ean nh\u1eadp kh\u00f4ng \u1edf tr\u1ea1ng th\u00e1i cho ph\u00e9p ch\u1ea5p nh\u1eadn");
    }

    @Test
    void should_throw_when_required_mapping_fields_are_missing() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();
        Map<String, String> incompleteMapping = Map.of("Email", "email");

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId)).thenReturn(Optional.of(session(sessionId, schoolId)));

        assertThatThrownBy(() -> useCase.execute(
                new AcceptSchoolClassUserImportCommand(schoolId, sessionId, incompleteMapping)))
                .hasMessage(SchoolClassUserMessages.IMPORT_MAPPING_MISSING_REQUIRED_FIELDS.key())
                .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(1));
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_MAPPING_MISSING_REQUIRED_FIELDS, MessageTestSupport.ENGLISH, "name")).isEqualTo("The import mapping is missing required fields: name");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_MAPPING_MISSING_REQUIRED_FIELDS, MessageTestSupport.VIETNAMESE, "name")).isEqualTo("\u00c1nh x\u1ea1 nh\u1eadp thi\u1ebfu c\u00e1c tr\u01b0\u1eddng b\u1eaft bu\u1ed9c: name");
    }

    @Test
    void should_throw_when_school_is_not_active() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, false);

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.SCHOOL_NOT_ACTIVE.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.SCHOOL_NOT_ACTIVE, MessageTestSupport.ENGLISH)).isEqualTo("The school is not active");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.SCHOOL_NOT_ACTIVE, MessageTestSupport.VIETNAMESE)).isEqualTo("Tr\u01b0\u1eddng kh\u00f4ng ho\u1ea1t \u0111\u1ed9ng");
    }

    @Test
    void should_throw_when_current_user_inactive() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, false, true);

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.CURRENT_USER_NOT_ACTIVE.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.CURRENT_USER_NOT_ACTIVE, MessageTestSupport.ENGLISH)).isEqualTo("The current user is not active");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.CURRENT_USER_NOT_ACTIVE, MessageTestSupport.VIETNAMESE)).isEqualTo("Ng\u01b0\u1eddi d\u00f9ng hi\u1ec7n t\u1ea1i kh\u00f4ng ho\u1ea1t \u0111\u1ed9ng");
    }

    @Test
    void should_throw_when_mark_queued_returns_zero() {
        UUID schoolId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID currentUserId = UUID.randomUUID();

        mockCurrentUserAndSchool(currentUserId, schoolId, true, true);
        when(importSessionRepository.findById(sessionId)).thenReturn(Optional.of(session(sessionId, schoolId)));
        when(importSessionRepository.markQueued(any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> useCase.execute(command(schoolId, sessionId)))
                .hasMessage(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS.key());
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS, MessageTestSupport.ENGLISH)).isEqualTo("The import session is not in a state that allows accepting, or it has expired");
        assertThat(MessageTestSupport.text(SchoolClassUserMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS, MessageTestSupport.VIETNAMESE)).isEqualTo("Phi\u00ean nh\u1eadp kh\u00f4ng \u1edf tr\u1ea1ng th\u00e1i cho ph\u00e9p ch\u1ea5p nh\u1eadn ho\u1eb7c \u0111\u00e3 h\u1ebft h\u1ea1n");
    }

    private void mockCurrentUserAndSchool(UUID currentUserId, UUID schoolId, boolean userActive, boolean schoolActive) {
        User user = new User();
        user.setId(currentUserId);
        user.setStatus(userActive ? UserStatus.ACTIVE : UserStatus.INACTIVE);
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(currentUserId);
        when(userRepository.findById(currentUserId)).thenReturn(Optional.of(user));
        when(schoolUserRepository.findByUserId(currentUserId))
            .thenReturn(Optional.of(SchoolUser.builder()
                .schoolId(schoolId)
                .userId(currentUserId)
                .startDate(Instant.now())
                .endDate(null)
                .build()));
        School school = new School();
        school.setId(schoolId);
        school.setActive(schoolActive);
        when(schoolRepository.findById(schoolId)).thenReturn(Optional.of(school));
    }

    private static AcceptSchoolClassUserImportCommand command(UUID schoolId, UUID sessionId) {
        return new AcceptSchoolClassUserImportCommand(schoolId, sessionId, mapping());
    }

    private static Map<String, String> mapping() {
        return Map.of("Email", "email", "Mã lớp", "classCode");
    }

    private static ImportSession session(UUID id, UUID schoolId) {
        return buildSession(id, schoolId, ImportType.SCHOOL_CLASS_USER, ImportSessionStatus.PREVIEWED, Instant.now().plus(1, ChronoUnit.DAYS));
    }

    private static ImportSession sessionWithType(UUID id, UUID schoolId, ImportType type) {
        return buildSession(id, schoolId, type, ImportSessionStatus.PREVIEWED, Instant.now().plus(1, ChronoUnit.DAYS));
    }

    private static ImportSession sessionWithStatus(UUID id, UUID schoolId, ImportSessionStatus status) {
        return buildSession(id, schoolId, ImportType.SCHOOL_CLASS_USER, status, Instant.now().plus(1, ChronoUnit.DAYS));
    }

    private static ImportSession expiredSession(UUID id, UUID schoolId) {
        return buildSession(id, schoolId, ImportType.SCHOOL_CLASS_USER, ImportSessionStatus.PREVIEWED, Instant.now().minus(1, ChronoUnit.HOURS));
    }

    private static ImportSession buildSession(UUID id, UUID schoolId, ImportType type, ImportSessionStatus status, Instant expiresAt) {
        return ImportSession.builder()
            .id(id)
            .schoolId(schoolId)
            .type(type)
            .fileName("class-users.csv")
            .originalHeadersJson("[]")
            .suggestedMappingJson("{}")
            .confirmedMappingJson(null)
            .validRows(0L)
            .invalidRows(0L)
            .importedRows(0L)
            .skippedRows(0L)
            .totalRows(2L)
            .failureReason(null)
            .status(status)
            .importedEntityId(null)
            .expiresAt(expiresAt)
            .claimedAt(null)
            .claimedBy(null)
            .leaseExpiresAt(null)
            .attempts(0)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .createdBy(UUID.randomUUID().toString())
            .updatedBy(UUID.randomUUID().toString())
            .build();
    }
}
