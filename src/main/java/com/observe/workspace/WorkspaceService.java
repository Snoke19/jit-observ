package com.observe.workspace;

import com.observe.controller.dto.WorkspaceDto;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
public class WorkspaceService {

    private final WorkspaceStore workspaceStore;
    private final WorkspaceRepository workspaceRepository;

    public WorkspaceService(WorkspaceRepository workspaceRepository, WorkspaceStore workspaceStore) {
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
        this.workspaceStore = Objects.requireNonNull(workspaceStore, "workspaceStore");
    }

    public Optional<Workspace> create(String name, String description) {
        Objects.requireNonNull(name, "name");
        return workspaceRepository.save(name, description);
    }

    public List<WorkspaceDto> findAll() {
        return workspaceRepository.findAll().stream()
            .map(data -> WorkspaceDto.builder()
                .id(data.getId())
                .name(data.getName())
                .description(data.getDescription())
                .createdAt(data.getCreatedAt())
                .sessionsCount(data.getSessions().size())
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

        for (Workspace.SessionInfo session : workspace.get().getSessions()) {
            workspaceStore.deleteSession(session.id().toString());
        }

        log.debug("Workspace deleted: id={}", id);
        return true;
    }
}
