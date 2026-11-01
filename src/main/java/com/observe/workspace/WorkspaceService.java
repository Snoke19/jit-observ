package com.observe.workspace;

import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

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
        return workspaceRepository.findAll().stream()
            .map(data -> WorkspaceDto.builder()
                .id(data.id())
                .name(data.name())
                .description(data.description())
                .createdAt(data.createdAt())
                .sessionsCount(data.sessions().size())
                .build())
            .collect(Collectors.toList());
    }

    public Optional<Workspace> findById(String id) {
        Objects.requireNonNull(id, "id");
        return workspaceRepository.findById(id);
    }

    public Optional<Workspace> update(String id, String name, String description) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        return workspaceRepository.update(id, name, description);
    }

    public boolean deleteById(String id) {
        Objects.requireNonNull(id, "id");

        Optional<Workspace> workspace = workspaceRepository.findById(id);
        if (workspace.isEmpty()) {
            return false;
        }

        if (!workspaceRepository.delete(id)) {
            return false;
        }

        for (Workspace.SessionInfo session : workspace.get().sessions()) {
            try {
                workspaceFileStore.deleteSession(session.id().toString());
            } catch (RuntimeException e) {
                log.warn("Workspace record deleted but filesystem cleanup failed: workspaceId={}, sessionId={}",
                    id, session.id(), e);
            }
        }

        log.debug("Workspace deleted: id={}", id);
        return true;
    }
}
