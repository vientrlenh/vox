package com.sep.vox.application.port.input.usecase.assessmentpolicysystem;

import com.sep.vox.domain.message.AssessmentPolicySystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.CreateAssessmentPolicyCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStrictness;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CreateSystemAssessmentPolicyUseCase implements IUseCase<List<CreateAssessmentPolicyCommand>, List<UUID>> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final SupportedLanguageRepository languageRepository;
    private final GradeLevelRepository gradeLevelRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    // Used to issue the next "version" number per scope across the whole batch.
    //
    // Since 2026-08-22 gradeLevelId is also part of the key: a system policy can now be declared per GRADE LEVEL. A grade level
    // is already a catalog shared across the whole system and is not tied to any school year, so a
    // template policy for "Grade 10" stays valid when a school opens next year's school year -- no need to declare it again.
    // null is still allowed = the template applies to every grade level, keeping the old behavior.
    private record VersionScopeKey(UUID languageId, UUID frameworkVersionId, UUID gradeLevelId) {}

    @Override
    @Transactional
    public List<UUID> execute(List<CreateAssessmentPolicyCommand> commands) {
        if (commands == null || commands.isEmpty()) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.LIST_ASSESSMENT_POLICIES_CREATE_MUST_NOT);
        }

        requireActiveSystemAdmin();

        List<AssessmentPolicy> policiesToSave = new ArrayList<>();
        Map<VersionScopeKey, Integer> nextVersionByScope = new HashMap<>();
        Set<VersionScopeKey> scopeClaimsInBatch = new HashSet<>();

        for (CreateAssessmentPolicyCommand command : commands) {
            policiesToSave.add(buildDraftPolicy(command, nextVersionByScope, scopeClaimsInBatch));
        }

        List<AssessmentPolicy> savedPolicies = assessmentPolicyRepository.saveAll(policiesToSave);
        return savedPolicies.stream().map(ap -> ap.getId()).toList();
    }

    private void requireActiveSystemAdmin() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId).orElseThrow(() -> new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_HAS_BEEN_LOCKED);
    }

    private AssessmentPolicy buildDraftPolicy(
            CreateAssessmentPolicyCommand command,
            Map<VersionScopeKey, Integer> nextVersionByScope,
            Set<VersionScopeKey> scopeClaimsInBatch) {
        FrameworkVersion frameworkVersion = requirePublishedFrameworkAndLanguage(command);
        requireSystemWideScope(command);
        requireTargetBand(command);
        requireValidEffectivePeriod(command);

        AssessmentPolicyStrictness strictness = command.strictness() != null ? command.strictness() : AssessmentPolicyStrictness.STANDARD;

        // Each new Policy in the batch takes its own version number within the same scope (language + framework),
        // because the DB is only unique by scope+version and does not distinguish by Rubric Version
        VersionScopeKey versionScopeKey = new VersionScopeKey(command.languageId(), command.frameworkVersionId(),
                command.gradeLevelId());

        claimScopeOnce(command, versionScopeKey, scopeClaimsInBatch);
        requireUsableRubricVersion(command, frameworkVersion);
        int nextVersion = nextVersionFor(versionScopeKey, nextVersionByScope);

        return AssessmentPolicy.draftSystemWide(command.gradeLevelId(), command.languageId(),
            command.frameworkVersionId(), command.rubricVersionId(), command.targetFrameworkBandId(), command.passingScore(),
            strictness, nextVersion, command.effectiveFrom(), command.effectiveTo());
    }

    private FrameworkVersion requirePublishedFrameworkAndLanguage(CreateAssessmentPolicyCommand command) {
        FrameworkVersion frameworkVersion = frameworkVersionRepository.findById(command.frameworkVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.FRAMEWORK_VERSION_NOT_FOUND));
        if (frameworkVersion.getStatus() != FrameworkVersionStatus.PUBLISHED) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.POLICY_CAN_ONLY_CREATED_ON_PUBLISHED);
        }
        if (!languageRepository.existsById(command.languageId())) {
            throw new ResourceNotFoundException(AssessmentPolicySystemMessages.LANGUAGE_DOES_NOT_EXIST);
        }
        return frameworkVersion;
    }

    private void requireSystemWideScope(CreateAssessmentPolicyCommand command) {
        // Grade level (optional). The SYSTEM flow has no school so it does NOT accept a school year / class --
        // those belong to one specific school. Only the Grade level is a system-wide concept.
        if (command.schoolGradeId() != null || command.schoolClassId() != null) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.SYSTEM_POLICY_CAN_ONLY_SCOPED_DOWN);
        }
        if (command.gradeLevelId() != null
                && gradeLevelRepository.findById(command.gradeLevelId()).isEmpty()) {
            throw new ResourceNotFoundException(AssessmentPolicySystemMessages.GRADE_LEVEL_NOT_FOUND);
        }
    }

    private void requireTargetBand(CreateAssessmentPolicyCommand command) {
        FrameworkResultBand targetBand = frameworkResultBandRepository.findById(command.targetFrameworkBandId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.TARGET_BAND_NOT_FOUND));
        if (!targetBand.getFrameworkVersionId().equals(command.frameworkVersionId())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.TARGET_BAND_MUST_BELONG_SELECTED_COMPETENCY);
        }
    }

    private void requireValidEffectivePeriod(CreateAssessmentPolicyCommand command) {
        if (command.effectiveFrom() == null) throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.START_DATE_MUST_NOT_EMPTY);
        if (command.effectiveTo() != null && command.effectiveFrom().isAfter(command.effectiveTo())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.END_DATE_MUST_NOT_BEFORE_START);
        }
    }

    /**
     * Each scope (language + framework version) may have EXACTLY ONE policy in effect.
     *
     * <p>Added 2026-08-14: before that the SYSTEM flow had no duplicate check at all -- neither inside the batch nor
     * against the DB -- so system policies overlapped freely while findActivePolicy could use only one of them.
     * See CreateSchoolAssessmentPolicyUseCase for the full reason.
     */
    private void claimScopeOnce(CreateAssessmentPolicyCommand command, VersionScopeKey versionScopeKey, Set<VersionScopeKey> scopeClaimsInBatch) {
        if (!scopeClaimsInBatch.add(versionScopeKey)) {
            throw new ResourceDuplicatedException(AssessmentPolicySystemMessages.SAME_CREATION_REQUEST_CONTAINS_TWO_ASSESSMENT);
        }
        if (assessmentPolicyRepository.existsActiveForScopeAnyRubricVersion(
                null, command.languageId(), command.frameworkVersionId(),
                command.gradeLevelId(), null, null)) {
            throw new ResourceDuplicatedException(AssessmentPolicySystemMessages.SCOPE_ALREADY_HAS_SYSTEM_ASSESSMENT_POLICY);
        }
    }

    /**
     * Several policies ARE ALLOWED to share one Rubric Version (V44 dropped the 1-1 constraint of V38): a specialised
     * class and a regular class of the same grade level need separate policies at Class scope but still grade with
     * the same set of criteria. What must stay unique is "each scope has only one policy in effect" -- checked
     * by the scope claim and by existsActiveForScopeAnyRubricVersion in {@link #claimScopeOnce}.
     */
    private void requireUsableRubricVersion(CreateAssessmentPolicyCommand command, FrameworkVersion frameworkVersion) {
        UUID rubricVersionId = command.rubricVersionId();
        RubricVersion rubricVersion = rubricVersionRepository.findById(rubricVersionId)
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.RUBRIC_VERSION_NOT_FOUND_ID, rubricVersionId));
        Rubric rubric = rubricRepository.findById(rubricVersion.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.PARENT_RUBRIC_NOT_FOUND_VERSION_ID, rubricVersionId));

        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.ONLY_SYSTEM_RUBRIC_MAY_USED_SYSTEM);
        }
        // Blocks ARCHIVED, does NOT block PUBLISHED -- see CreateSchoolAssessmentPolicyUseCase for the full reason.
        // Both flows must read this rule the same way, otherwise the system template and the school's copy
        // would have two different lifecycles.
        if (rubricVersion.getStatus() == RubricStatus.ARCHIVED) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.POLICY_CANNOT_ATTACHED_ARCHIVED_ARCHIVED_RUBRIC);
        }
        if (!rubric.getFrameworkId().equals(frameworkVersion.getFrameworkId())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.RUBRIC_VERSION_AND_COMPETENCY_FRAMEWORK_DO);
        }
    }

    private int nextVersionFor(VersionScopeKey versionScopeKey, Map<VersionScopeKey, Integer> nextVersionByScope) {
        int nextVersion = nextVersionByScope.computeIfAbsent(versionScopeKey, key ->
                assessmentPolicyRepository.findMaxVersionForScope(
                        null, key.languageId(), key.frameworkVersionId(),
                        key.gradeLevelId(), null, null) + 1);
        nextVersionByScope.put(versionScopeKey, nextVersion + 1);
        return nextVersion;
    }
}
