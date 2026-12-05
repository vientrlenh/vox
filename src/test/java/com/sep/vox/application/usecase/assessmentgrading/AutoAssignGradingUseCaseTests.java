package com.sep.vox.application.usecase.assessmentgrading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.port.input.service.GradingAssignmentNotificationService;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.assessmentgrading.AutoAssignGradingCommand;
import com.sep.vox.application.port.input.service.AssessmentGradingAccessService;
import com.sep.vox.application.port.input.usecase.assessmentgrading.AutoAssignGradingUseCase;
import com.sep.vox.application.query.repository.AssessmentGradingQueryRepository;
import com.sep.vox.domain.model.assessment.AssessmentGradingAssignment;
import com.sep.vox.domain.model.assessment.GradingAssignmentStatus;
import com.sep.vox.domain.model.assessment.GradingRoundType;
import com.sep.vox.domain.model.assessment.GradingSampleSelectionMode;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.message.AssessmentGradingMessages;
import com.sep.vox.support.MessageTestSupport;

public class AutoAssignGradingUseCaseTests {

    private AssessmentGradingAssignmentRepository assessmentGradingAssignmentRepository;
    private AssessmentGradingQueryRepository assessmentGradingQueryRepository;
    private AssessmentGradingAccessService assessmentGradingAccessService;
    private AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private AutoAssignGradingUseCase useCase;

    private final UUID adminId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID anh = UUID.randomUUID();
    private final UUID binh = UUID.randomUUID();
    private final UUID chi = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        assessmentGradingAssignmentRepository = mock(AssessmentGradingAssignmentRepository.class);
        assessmentGradingQueryRepository = mock(AssessmentGradingQueryRepository.class);
        assessmentGradingAccessService = mock(AssessmentGradingAccessService.class);
        assessmentCandidateResultRepository = mock(AssessmentCandidateResultRepository.class);
        useCase = new AutoAssignGradingUseCase(
            assessmentGradingAssignmentRepository, assessmentCandidateResultRepository, assessmentGradingQueryRepository,
            assessmentGradingAccessService,
            mock(GradingAssignmentNotificationService.class));

        when(assessmentGradingAccessService.requireActiveUserId()).thenReturn(adminId);
        when(assessmentGradingAccessService.requireCurrentSchoolId(adminId)).thenReturn(schoolId);
        when(assessmentGradingQueryRepository.findTeacherIdsInSchool(eq(schoolId), anyCollection()))
            .thenReturn(Set.of(anh, binh, chi));
        when(assessmentGradingQueryRepository.assignedLoadByTeacherIds(anyCollection())).thenReturn(Map.of());
        when(assessmentGradingAssignmentRepository.saveAll(anyList())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<AssessmentGradingAssignment> assignments = (List<AssessmentGradingAssignment>) invocation.getArgument(0);
            assignments.forEach(assignment -> assignment.setId(UUID.randomUUID()));
            return assignments;
        });
    }

    private void givenUnassignedResults(int count) {
        List<UUID> ids = new ArrayList<UUID>();
        for (int index = 0; index < count; index++) {
            ids.add(UUID.randomUUID());
        }
        when(assessmentGradingQueryRepository.findAssignableResultIds(eq(schoolId), eq(assessmentId), eq(null), anyCollection()))
            .thenReturn(ids);
        when(assessmentCandidateResultRepository.findByIdIn(anyCollection())).thenReturn(List.of());
    }

    private AutoAssignGradingCommand command(UUID... teacherIds) {
        return new AutoAssignGradingCommand(assessmentId, null, GradingRoundType.INITIAL,
            GradingSampleSelectionMode.ALL, null, null, null, List.of(teacherIds));
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentGradingAssignment> captureSaved() {
        ArgumentCaptor<List<AssessmentGradingAssignment>> captor = (ArgumentCaptor<List<AssessmentGradingAssignment>>) (ArgumentCaptor<?>)
            ArgumentCaptor.forClass(List.class);
        verify(assessmentGradingAssignmentRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private Map<UUID, Long> countByTeacher(List<AssessmentGradingAssignment> assignments) {
        Map<UUID, Long> counts = new java.util.HashMap<UUID, Long>();
        assignments.forEach(assignment ->
            counts.merge(
                assignment.getTeacherId(), 
                1L, 
                (existingCount, increment) -> existingCount == null ? increment : existingCount + increment));
        return counts;
    }

    @Test
    void should_split_evenly_when_the_count_divides() {
        givenUnassignedResults(6);

        useCase.execute(command(anh, binh, chi));

        Map<UUID, Long> counts = countByTeacher(captureSaved());
        assertThat(counts).containsOnlyKeys(anh, binh, chi);
        assertThat(counts.values()).containsExactly(2L, 2L, 2L);
    }

    @Test
    void should_give_the_remainder_to_the_first_teachers_in_order() {
        givenUnassignedResults(7);

        useCase.execute(command(anh, binh, chi));

        // 7 submissions / 3 people: ties go to whoever comes first, so the remainder falls to Anh.
        Map<UUID, Long> counts = countByTeacher(captureSaved());
        assertThat(counts.get(anh)).isEqualTo(3L);
        assertThat(counts.get(binh)).isEqualTo(2L);
        assertThat(counts.get(chi)).isEqualTo(2L);
    }

    @Test
    void should_start_from_current_load_instead_of_zero() {
        givenUnassignedResults(3);
        // Anh is holding 5 submissions, Binh 0, Chi 0 -> Anh should not receive more in this round.
        when(assessmentGradingQueryRepository.assignedLoadByTeacherIds(anyCollection()))
            .thenReturn(Map.of(anh, 5L, binh, 0L, chi, 0L));

        useCase.execute(command(anh, binh, chi));

        Map<UUID, Long> counts = countByTeacher(captureSaved());
        assertThat(counts).doesNotContainKey(anh);
        assertThat(counts.get(binh)).isEqualTo(2L);
        assertThat(counts.get(chi)).isEqualTo(1L);
    }

    @Test
    void should_mark_every_created_assignment_as_assigned_by_the_admin() {
        givenUnassignedResults(2);

        useCase.execute(command(anh, binh));

        assertThat(captureSaved()).allSatisfy(assignment -> {
            assertThat(assignment.getStatus()).isEqualTo(GradingAssignmentStatus.ASSIGNED);
            assertThat(assignment.getAssignedBy()).isEqualTo(adminId);
        });
    }

    @Test
    void should_do_nothing_when_every_result_is_already_assigned() {
        givenUnassignedResults(0);

        assertThat(useCase.execute(command(anh, binh))).isEmpty();
        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    @Test
    void should_reject_when_neither_assessment_nor_schedule_is_given() {
        assertThatThrownBy(() ->
            useCase.execute(new AutoAssignGradingCommand(null, null, GradingRoundType.INITIAL,
                GradingSampleSelectionMode.ALL, null, null, null, List.of(anh))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_ASSESSMENT_SCHEDULE_MUST_SELECTED_AUTOMATIC.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_ASSESSMENT_SCHEDULE_MUST_SELECTED_AUTOMATIC, MessageTestSupport.ENGLISH)).isEqualTo("An assessment or an assessment schedule must be selected for automatic assignment.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_ASSESSMENT_SCHEDULE_MUST_SELECTED_AUTOMATIC, MessageTestSupport.VIETNAMESE)).isEqualTo("Ph\u1ea3i ch\u1ecdn m\u1ed9t b\u00e0i \u0111\u00e1nh gi\u00e1 ho\u1eb7c m\u1ed9t l\u1ecbch b\u00e0i \u0111\u00e1nh gi\u00e1 \u0111\u1ec3 ph\u00e2n c\u00f4ng t\u1ef1 \u0111\u1ed9ng.");

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    @Test
    void should_reject_an_empty_teacher_group() {
        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.AT_LEAST_ONE_TEACHER_MUST_SELECTED.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.AT_LEAST_ONE_TEACHER_MUST_SELECTED, MessageTestSupport.ENGLISH)).isEqualTo("At least one teacher must be selected for assignment.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.AT_LEAST_ONE_TEACHER_MUST_SELECTED, MessageTestSupport.VIETNAMESE)).isEqualTo("Ph\u1ea3i ch\u1ecdn \u00edt nh\u1ea5t m\u1ed9t gi\u00e1o vi\u00ean \u0111\u1ec3 ph\u00e2n c\u00f4ng.");
    }

    @Test
    void should_reject_duplicate_teachers() {
        assertThatThrownBy(() -> useCase.execute(command(anh, anh)))
            .isInstanceOf(ResourceDuplicatedException.class)
            .hasMessage(AssessmentGradingMessages.SAME_TEACHER_MUST_NOT_SELECTED_TWICE.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SAME_TEACHER_MUST_NOT_SELECTED_TWICE, MessageTestSupport.ENGLISH)).isEqualTo("The same teacher must not be selected twice.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SAME_TEACHER_MUST_NOT_SELECTED_TWICE, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng \u0111\u01b0\u1ee3c ch\u1ecdn c\u00f9ng m\u1ed9t gi\u00e1o vi\u00ean hai l\u1ea7n.");
    }

    @Test
    void should_reject_a_grader_who_is_not_a_teacher_of_the_same_school() {
        // The query filter only returns Anh -- Binh is not in the school, so is excluded.
        when(assessmentGradingQueryRepository.findTeacherIdsInSchool(eq(schoolId), anyCollection()))
            .thenReturn(Set.of(anh));

        assertThatThrownBy(() -> useCase.execute(command(anh, binh)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT, MessageTestSupport.ENGLISH)).isEqualTo("The grader must be a teacher of the same school as the assessment.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT, MessageTestSupport.VIETNAMESE)).isEqualTo("Ng\u01b0\u1eddi ch\u1ea5m ph\u1ea3i l\u00e0 gi\u00e1o vi\u00ean c\u1ee7a c\u00f9ng tr\u01b0\u1eddng v\u1edbi b\u00e0i \u0111\u00e1nh gi\u00e1.");

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    @Test
    void should_only_take_a_percentage_of_the_pool_when_sampling_randomly() {
        givenUnassignedResults(10);

        useCase.execute(new AutoAssignGradingCommand(assessmentId, null, GradingRoundType.SPOT_CHECK,
            GradingSampleSelectionMode.RANDOM_PERCENT, 30, null, null, List.of(anh, binh)));

        // The post-check does not look at 100% of the submissions; 30% of 10 is 3.
        assertThat(captureSaved()).hasSize(3);
    }

    @Test
    void should_reject_a_random_sample_without_a_percentage() {
        givenUnassignedResults(10);

        assertThatThrownBy(() -> useCase.execute(new AutoAssignGradingCommand(
            assessmentId, null, GradingRoundType.SPOT_CHECK,
            GradingSampleSelectionMode.RANDOM_PERCENT, null, null, null, List.of(anh))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("1 - 100");

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    @Test
    void should_stamp_the_round_type_on_every_assignment() {
        givenUnassignedResults(2);

        useCase.execute(new AutoAssignGradingCommand(assessmentId, null, GradingRoundType.SPOT_CHECK,
            null, null, null, null, List.of(anh)));

        assertThat(captureSaved()).allSatisfy(assignment ->
            assertThat(assignment.getRoundType()).isEqualTo(GradingRoundType.SPOT_CHECK));
    }
}
