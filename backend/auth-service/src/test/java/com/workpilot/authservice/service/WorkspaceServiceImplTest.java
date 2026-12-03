package com.workpilot.authservice.service;

import com.workpilot.authservice.dto.AddMemberRequest;
import com.workpilot.authservice.dto.MemberResponse;
import com.workpilot.authservice.entity.User;
import com.workpilot.authservice.entity.Workspace;
import com.workpilot.authservice.entity.WorkspaceMembership;
import com.workpilot.authservice.entity.WorkspaceRole;
import com.workpilot.authservice.exception.InsufficientPermissionException;
import com.workpilot.authservice.exception.MemberAlreadyExistsException;
import com.workpilot.authservice.exception.UserNotFoundException;
import com.workpilot.authservice.exception.WorkspaceNotFoundException;
import com.workpilot.authservice.repository.UserRepository;
import com.workpilot.authservice.repository.WorkspaceMembershipRepository;
import com.workpilot.authservice.repository.WorkspaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import com.workpilot.authservice.dto.ChangeRoleRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceImplTest {

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMembershipRepository membershipRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private WorkspaceServiceImpl workspaceService;

    private UUID workspaceId;
    private Workspace workspace;
    private User caller;
    private User candidate;

    @BeforeEach
    void setUp() {
        workspaceId = UUID.randomUUID();
        workspace = new Workspace("Acme", "acme");
        ReflectionTestUtils.setField(workspace, "id", workspaceId);

        caller = newUser("Caller", "caller@example.com");
        candidate = newUser("Candidate", "candidate@example.com");
    }

    // ---------- helpers ----------

    private User newUser(String name, String email) {
        User user = new User(name, email, "hash", true);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    // Makes the fake repository say: "this caller has this role in the workspace".
    private void callerHasRole(WorkspaceRole role) {
        when(membershipRepository.findByUser_IdAndWorkspace_Id(caller.getId(), workspaceId))
                .thenReturn(Optional.of(new WorkspaceMembership(caller, workspace, role)));
    }

    private AddMemberRequest request(String email, WorkspaceRole role) {
        AddMemberRequest request = new AddMemberRequest();
        request.setEmail(email);
        request.setRole(role);
        return request;
    }
    private ChangeRoleRequest roleRequest(WorkspaceRole role) {
        ChangeRoleRequest request = new ChangeRoleRequest();
        request.setRole(role);
        return request;
    }

    // ---------- listMembers ----------

    @Test
    void listMembers_callerNotInWorkspace_throwsWorkspaceNotFound() {
        when(membershipRepository.findByUser_IdAndWorkspace_Id(caller.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.listMembers(workspaceId, caller))
                .isInstanceOf(WorkspaceNotFoundException.class)
                .hasMessage("Workspace not found");
        verify(membershipRepository, never())
                .findAllByWorkspace_IdOrderByJoinedAtAsc(workspaceId);
    }

    @Test
    void listMembers_customerCaller_isForbiddenBeforeLoadingMembers() {
        callerHasRole(WorkspaceRole.CUSTOMER);

        assertThatThrownBy(() -> workspaceService.listMembers(workspaceId, caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("Only staff can list workspace members");
        verify(membershipRepository, never())
                .findAllByWorkspace_IdOrderByJoinedAtAsc(workspaceId);
    }

    @ParameterizedTest
    @EnumSource(value = WorkspaceRole.class, names = {"AGENT", "ADMIN", "OWNER"})
    void listMembers_staffCaller_returnsMembers(WorkspaceRole role) {
        callerHasRole(role);
        User secondCandidate = newUser("Second candidate", "second@example.com");
        WorkspaceMembership firstMember =
                new WorkspaceMembership(candidate, workspace, WorkspaceRole.AGENT);
        WorkspaceMembership secondMember =
                new WorkspaceMembership(secondCandidate, workspace, WorkspaceRole.CUSTOMER);
        when(membershipRepository.findAllByWorkspace_IdOrderByJoinedAtAsc(workspaceId))
                .thenReturn(List.of(firstMember, secondMember));

        List<MemberResponse> responses = workspaceService.listMembers(workspaceId, caller);

        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).getUserId()).isEqualTo(candidate.getId());
        assertThat(responses.get(0).getFullName()).isEqualTo("Candidate");
        assertThat(responses.get(0).getEmail()).isEqualTo("candidate@example.com");
        assertThat(responses.get(0).getRole()).isEqualTo(WorkspaceRole.AGENT);
        assertThat(responses.get(1).getUserId()).isEqualTo(secondCandidate.getId());
        assertThat(responses.get(1).getFullName()).isEqualTo("Second candidate");
        assertThat(responses.get(1).getEmail()).isEqualTo("second@example.com");
        assertThat(responses.get(1).getRole()).isEqualTo(WorkspaceRole.CUSTOMER);
        verify(membershipRepository).findAllByWorkspace_IdOrderByJoinedAtAsc(workspaceId);
    }

    // ---------- getMember ----------

    @Test
    void getMember_existingMember_returnsMemberResponse() {
        callerHasRole(WorkspaceRole.CUSTOMER);
        when(membershipRepository.findByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(Optional.of(
                        new WorkspaceMembership(candidate, workspace, WorkspaceRole.AGENT)));

        MemberResponse response = workspaceService.getMember(workspaceId, candidate.getId(), caller);

        assertThat(response.getUserId()).isEqualTo(candidate.getId());
        assertThat(response.getFullName()).isEqualTo("Candidate");
        assertThat(response.getEmail()).isEqualTo("candidate@example.com");
        assertThat(response.getRole()).isEqualTo(WorkspaceRole.AGENT);
    }

    @Test
    void getMember_targetNotInWorkspace_throwsUserNotFound() {
        callerHasRole(WorkspaceRole.CUSTOMER);
        when(membershipRepository.findByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.getMember(
                workspaceId, candidate.getId(), caller))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("User is not a member of this workspace");
    }

    @Test
    void getMember_callerNotInWorkspace_throwsWorkspaceNotFound() {
        when(membershipRepository.findByUser_IdAndWorkspace_Id(caller.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.getMember(
                workspaceId, candidate.getId(), caller))
                .isInstanceOf(WorkspaceNotFoundException.class)
                .hasMessage("Workspace not found");
    }

    // ---------- addMember ----------

    @Test
    void addMember_ownerAddsAgent_succeeds() {
        callerHasRole(WorkspaceRole.OWNER);
        when(userRepository.findByEmail("candidate@example.com"))
                .thenReturn(Optional.of(candidate));
        when(membershipRepository.existsByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(false);
        when(membershipRepository.save(any(WorkspaceMembership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MemberResponse response = workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.AGENT), caller);

        assertThat(response.getUserId()).isEqualTo(candidate.getId());
        assertThat(response.getEmail()).isEqualTo("candidate@example.com");
        assertThat(response.getRole()).isEqualTo(WorkspaceRole.AGENT);
        verify(membershipRepository).save(any(WorkspaceMembership.class));
    }

    @Test
    void addMember_adminAddsAgent_succeeds() {
        callerHasRole(WorkspaceRole.ADMIN);
        when(userRepository.findByEmail("candidate@example.com"))
                .thenReturn(Optional.of(candidate));
        when(membershipRepository.existsByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(false);
        when(membershipRepository.save(any(WorkspaceMembership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MemberResponse response = workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.AGENT), caller);

        assertThat(response.getRole()).isEqualTo(WorkspaceRole.AGENT);
    }

    @Test
    void addMember_callerNotInWorkspace_throwsWorkspaceNotFound() {
        when(membershipRepository.findByUser_IdAndWorkspace_Id(caller.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.AGENT), caller))
                .isInstanceOf(WorkspaceNotFoundException.class)
                .hasMessage("Workspace not found");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void addMember_agentCaller_isForbidden() {
        callerHasRole(WorkspaceRole.AGENT);

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.AGENT), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("Only owners and admins can add members");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void addMember_assigningOwnerRole_isForbidden() {
        callerHasRole(WorkspaceRole.OWNER);

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.OWNER), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("The owner role cannot be assigned");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void addMember_adminAddsAdmin_isForbidden() {
        callerHasRole(WorkspaceRole.ADMIN);

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.ADMIN), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("Only the owner can add admins");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void addMember_unknownEmail_throwsUserNotFound() {
        callerHasRole(WorkspaceRole.OWNER);
        when(userRepository.findByEmail("nobody@example.com"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("nobody@example.com", WorkspaceRole.AGENT), caller))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("No registered user with that email");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void addMember_alreadyMember_throwsConflict() {
        callerHasRole(WorkspaceRole.OWNER);
        when(userRepository.findByEmail("candidate@example.com"))
                .thenReturn(Optional.of(candidate));
        when(membershipRepository.existsByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(true);

        assertThatThrownBy(() -> workspaceService.addMember(
                workspaceId, request("candidate@example.com", WorkspaceRole.AGENT), caller))
                .isInstanceOf(MemberAlreadyExistsException.class)
                .hasMessage("User is already a member of this workspace");

        verify(membershipRepository, never()).save(any());
    }
    // ---------- changeMemberRole ----------

    @Test
    void changeRole_ownerPromotesAgentToAdmin_succeeds() {
        callerHasRole(WorkspaceRole.OWNER);
        WorkspaceMembership target =
                new WorkspaceMembership(candidate, workspace, WorkspaceRole.AGENT);
        when(membershipRepository.findByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(Optional.of(target));
        when(membershipRepository.save(any(WorkspaceMembership.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MemberResponse response = workspaceService.changeMemberRole(
                workspaceId, candidate.getId(), roleRequest(WorkspaceRole.ADMIN), caller);

        assertThat(response.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(target.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        verify(membershipRepository).save(target);
    }

    @Test
    void changeRole_callerNotInWorkspace_throwsWorkspaceNotFound() {
        when(membershipRepository.findByUser_IdAndWorkspace_Id(caller.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.changeMemberRole(
                workspaceId, candidate.getId(), roleRequest(WorkspaceRole.ADMIN), caller))
                .isInstanceOf(WorkspaceNotFoundException.class)
                .hasMessage("Workspace not found");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void changeRole_adminCaller_isForbidden() {
        callerHasRole(WorkspaceRole.ADMIN);

        assertThatThrownBy(() -> workspaceService.changeMemberRole(
                workspaceId, candidate.getId(), roleRequest(WorkspaceRole.AGENT), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("Only the owner can change roles");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void changeRole_toOwner_isForbidden() {
        callerHasRole(WorkspaceRole.OWNER);

        assertThatThrownBy(() -> workspaceService.changeMemberRole(
                workspaceId, candidate.getId(), roleRequest(WorkspaceRole.OWNER), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("The owner role cannot be assigned");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void changeRole_targetNotInWorkspace_throwsUserNotFound() {
        callerHasRole(WorkspaceRole.OWNER);
        when(membershipRepository.findByUser_IdAndWorkspace_Id(candidate.getId(), workspaceId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> workspaceService.changeMemberRole(
                workspaceId, candidate.getId(), roleRequest(WorkspaceRole.AGENT), caller))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("User is not a member of this workspace");

        verify(membershipRepository, never()).save(any());
    }

    @Test
    void changeRole_ownerChangingOwnRole_isForbidden() {
        // The caller is the owner and also the target.
        callerHasRole(WorkspaceRole.OWNER);

        assertThatThrownBy(() -> workspaceService.changeMemberRole(
                workspaceId, caller.getId(), roleRequest(WorkspaceRole.AGENT), caller))
                .isInstanceOf(InsufficientPermissionException.class)
                .hasMessage("The owner's role cannot be changed");

        verify(membershipRepository, never()).save(any());
    }
}
