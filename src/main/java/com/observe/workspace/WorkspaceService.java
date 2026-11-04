package com.observe.workspace;

import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public class WorkspaceService {

    private final WorkspaceFileStore workspaceFileStore;
    private final WorkspaceRepository workspaceRepository;

    public WorkspaceService(WorkspaceRepository workspaceRepository, WorkspaceFileStore workspaceFileStore) {
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
        this.workspaceFileStore = Objects.requireNonNull(workspaceFileStore, "workspaceFileStore");
    }

    public Optional<Workspace> create(String name, String description) {
        Objects.requireNonNull(name, "name");
        return workspaceRepository.save(name, description);
    }

    public List<WorkspaceDto> findAll() {
        List<WorkspaceDto> result = workspaceRepository.findAll().stream()
            .map(this::toDto)
            .toList();

        log.debug("Workspaces listed: count={}", result.size());
        return result;
    }

    public Optional<Workspace> update(String workspaceId, String name, String description) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(name, "name");

        return workspaceRepository.update(workspaceId, name, description);
    }

    public boolean deleteById(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        Optional<Workspace> workspace = workspaceRepository.findById(workspaceId);
        if (workspace.isEmpty()) return false;

        if (!workspaceRepository.delete(workspaceId)) {
            log.error("Workspace delete failed despite record existing: id={}", workspaceId);
            return false;
        }

        cleanupSessionFiles(workspaceId, workspace.get().sessions());
        return true;
    }

    private void cleanupSessionFiles(String workspaceId, List<Workspace.SessionInfo> sessions) {
        for (Workspace.SessionInfo session : sessions) {
            try {
                workspaceFileStore.deleteSession(session.id().toString());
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
