package com.observe.domain.workspace;

import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.workspace.dto.WorkspaceDto;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.WorkspaceConflictException;
import com.observe.exception.WorkspaceMissingException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.transaction.TransactionManager;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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

    public WorkspaceDto create(String name, String description) {
        try {
            Workspace created = workspaceRepository.save(Workspace.of(UUID.randomUUID(), name, description, Instant.now()));
            return toDto(created, 0);
        } catch (PersistenceConstraintViolationException e) {
            if (e.getType() == PersistenceConstraintViolationException.Type.UNIQUE) {
                throw new WorkspaceConflictException("Workspace name already exists: " + name, e);
            }
            throw e;
        }
    }

    public List<WorkspaceDto> findAll() {
        return workspaceRepository.findAll();
    }

    public WorkspaceDto update(String workspaceId, String name, String description) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = workspaceId.toLowerCase(Locale.ROOT);

        Workspace existing = workspaceRepository.findById(id)
            .orElseThrow(() -> new WorkspaceMissingException(id));

        Workspace updated;
        try {
            updated = workspaceRepository.update(Workspace.of(existing.id(), name, description, existing.createdAt()))
                .orElseThrow(() -> new WorkspaceMissingException(id));
        } catch (PersistenceConstraintViolationException e) {
            if (e.getType() == PersistenceConstraintViolationException.Type.UNIQUE) {
                throw new WorkspaceConflictException("Workspace name already exists: " + name, e);
            }
            throw e;
        }

        return toDto(updated, workspaceRepository.countSessionsByWorkspaceId(id));
    }

    public void deleteById(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = workspaceId.toLowerCase(Locale.ROOT);

        List<UUID> sessionIds = transactionManager.execute(() -> {
            List<UUID> ids = workspaceRepository.findSessionIdsByWorkspaceId(id);
            if (!workspaceRepository.deleteById(id)) {
                throw new WorkspaceMissingException(id);
            }
            return ids;
        });

        cleanupSessionFiles(id, sessionIds);
    }

    private void cleanupSessionFiles(String workspaceId, List<UUID> sessionIds) {
        for (UUID sessionId : sessionIds) {
            try {
                sessionFileStore.delete(sessionId.toString());
            } catch (RuntimeException e) {
                log.warn("Workspace deleted but session file cleanup failed: workspaceId={}, sessionId={}", workspaceId, sessionId, e);
            }
        }
    }

    private WorkspaceDto toDto(Workspace workspace, int sessionCount) {
        return new WorkspaceDto(workspace.id(), workspace.name(), workspace.description(), workspace.createdAt(), sessionCount);
    }
}
