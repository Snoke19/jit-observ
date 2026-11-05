package com.observe.workspace;

import com.observe.exception.WorkspaceMissingException;
import com.observe.session.file_store.SessionFileStore;
import com.observe.shared.transaction.TransactionManager;
import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class WorkspaceService {

    @NonNull
    private final SessionFileStore sessionFileStore;
    @NonNull
    private final TransactionManager transactionManager;
    @NonNull
    private final WorkspaceRepository workspaceRepository;

    public Workspace create(String name, String description) {
        return workspaceRepository.save(Workspace.of(UUID.randomUUID(), name, description, Instant.now()));
    }

    public List<WorkspaceDto> findAll() {
        return workspaceRepository.findAll().stream().map(this::toDto).toList();
    }

    public Optional<Workspace> update(String workspaceId, String name, String description) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        return workspaceRepository.update(Workspace.of(UUID.fromString(workspaceId), name, description));
    }

    public void deleteById(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        Workspace workspace = transactionManager.execute(() -> {
            Workspace existing = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceMissingException(workspaceId));

            if (!workspaceRepository.deleteById(workspaceId)) {
                throw new WorkspaceMissingException(workspaceId);
            }
            return existing;
        });

        cleanupSessionFiles(workspaceId, workspace.sessions());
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

    private WorkspaceDto toDto(Workspace w) {
        return new WorkspaceDto(UUID.fromString(w.id().toString()), w.name(), w.description(), w.createdAt(), w.sessions().size());
    }
}
