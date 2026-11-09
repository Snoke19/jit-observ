import type {ComponentProps} from 'react';
import {describe, expect, it} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api';
import {WorkspaceRow} from '@/features/workspaces/WorkspaceRow.tsx';
import WorkspaceTable from '@/features/workspaces/WorkspaceTable.tsx';
import WorkspaceToolbar from '@/features/workspaces/WorkspaceToolbar.tsx';

const workspace: WorkspaceSummary = {
    id: 'ws-1',
    name: 'alpha',
    description: 'first workspace',
    createdAt: '2026-10-06T10:00:00Z',
    sessionCount: 2,
};

const noop = () => undefined;

describe('workspace action contracts', () => {
    it('requires every row action callback', () => {
        // @ts-expect-error onOpen is required
        const missingOpen: ComponentProps<typeof WorkspaceRow> = {workspace, onEdit: noop, onDelete: noop};
        // @ts-expect-error onEdit is required
        const missingEdit: ComponentProps<typeof WorkspaceRow> = {workspace, onOpen: noop, onDelete: noop};
        // @ts-expect-error onDelete is required
        const missingDelete: ComponentProps<typeof WorkspaceRow> = {workspace, onOpen: noop, onEdit: noop};

        expect([missingOpen, missingEdit, missingDelete]).toHaveLength(3);
    });

    it('requires every table callback and the collection state', () => {
        // @ts-expect-error onOpenWorkspace is required
        const missingOpen: ComponentProps<typeof WorkspaceTable> = {
            workspaces: [],
            onWorkspacesChange: noop,
            loading: false,
            loadError: null,
            onRetry: noop,
        };
        // @ts-expect-error onWorkspacesChange is required
        const missingChange: ComponentProps<typeof WorkspaceTable> = {
            workspaces: [],
            loading: false,
            loadError: null,
            onRetry: noop,
            onOpenWorkspace: noop,
        };
        // @ts-expect-error onRetry is required
        const missingRetry: ComponentProps<typeof WorkspaceTable> = {
            workspaces: [],
            onWorkspacesChange: noop,
            loading: false,
            loadError: null,
            onOpenWorkspace: noop,
        };

        expect([missingOpen, missingChange, missingRetry]).toHaveLength(3);
    });

    it('requires the toolbar action callbacks and filter state', () => {
        // @ts-expect-error onCreateWorkspace is required
        const missingCreate: ComponentProps<typeof WorkspaceToolbar> = {
            filterValue: '',
            countWorkspaces: 0,
            onFilterChange: noop,
        };
        // @ts-expect-error onFilterChange is required
        const missingFilter: ComponentProps<typeof WorkspaceToolbar> = {
            filterValue: '',
            countWorkspaces: 0,
            onCreateWorkspace: noop,
        };
        // @ts-expect-error filterValue is required
        const missingFilterValue: ComponentProps<typeof WorkspaceToolbar> = {
            countWorkspaces: 0,
            onCreateWorkspace: noop,
            onFilterChange: noop,
        };
        // @ts-expect-error countWorkspaces is required
        const missingCount: ComponentProps<typeof WorkspaceToolbar> = {
            filterValue: '',
            onCreateWorkspace: noop,
            onFilterChange: noop,
        };

        expect([missingCreate, missingFilter, missingFilterValue, missingCount]).toHaveLength(4);
    });
});
