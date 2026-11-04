package com.observe.workspace;

import com.observe.session.file_store.SessionFileStore;
import com.observe.shared.transaction.TransactionManager;
import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public class WorkspaceService {

    private final SessionFileStore sessionFileStore;
    private final TransactionManager transactionManager;
    private final WorkspaceRepository workspaceRepository;

    public WorkspaceService(SessionFileStore sessionFileStore,
                            TransactionManager transactionManager,
                            WorkspaceRepository workspaceRepository) {
        this.sessionFileStore = Objects.requireNonNull(sessionFileStore, "sessionFileStore");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
    }

    public Optional<Workspace> create(String name, String description) {
        Objects.requireNonNull(name, "name");
        return Optional.of(workspaceRepository.save(name, description));
    }

    public List<WorkspaceDto> findAll() {
        return workspaceRepository.findAll().stream()
            .map(this::toDto)
            .toList();
    }

    public Optional<Workspace> update(String workspaceId, String name, String description) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(name, "name");

        return workspaceRepository.update(workspaceId, name, description);
    }

    public boolean deleteById(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        List<Workspace.SessionInfo> deletedSessions = transactionManager.execute(() -> deleteWorkspaceRow(workspaceId));
        if (deletedSessions.isEmpty()) return false;

        cleanupSessionFiles(workspaceId, deletedSessions);
        return true;
    }

    private List<Workspace.SessionInfo> deleteWorkspaceRow(String workspaceId) {
        Optional<Workspace> workspace = workspaceRepository.findById(workspaceId);
        if (workspace.isEmpty()) return List.of();

        if (!workspaceRepository.delete(workspaceId)) {
            log.error("Workspace delete failed despite record existing: id={}", workspaceId);
            return List.of();
        }

        return workspace.get().sessions();
    }

    private void cleanupSessionFiles(String workspaceId, List<Workspace.SessionInfo> sessions) {
        for (Workspace.SessionInfo session : sessions) {
            try {
                sessionFileStore.delete(session.id().toString());
            } catch (RuntimeException e) {
                log.warn("Workspace deleted but session file cleanup failed: workspaceId={}, sessionId={}", workspaceId, session.id(), e);
            }
        }
    }

    private WorkspaceDto toDto(Workspace workspace) {
        return new WorkspaceDto(
            workspace.id(),
            workspace.name(),
            workspace.description(),
            workspace.createdAt(),
            workspace.sessions().size()
        );
    }
}
