import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {MemoryRouter} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {MethodsTable} from '@/features/workbench/methods/components/MethodsTable.tsx';
import {seedMethod} from './seeds.ts';

const EXPECTED_HEADERS = [
    'Compile Id',
    'Method',
    'Tier',
    'Level',
    'iicount',
    'Compiles',
    'Native Size',
    'Queued',
    'Compile Start',
    'NMethod Emit',
];

describe('MethodsTable', () => {
    afterEach(cleanup);

    it('renders all column headers and method rows inside a sticky-header scroll container', () => {
        const methods = [
            seedMethod({compileId: '11', methodName: 'alpha'}),
            seedMethod({compileId: null, methodName: 'beta', signature: null}),
        ];
        const {container} = render(
            <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/methods']}>
                <MethodsTable
                    methods={methods}
                    sort={{key: 'compileId', direction: 'asc'}}
                    onSortToggle={vi.fn()}
                />
            </MemoryRouter>,
        );

        for (const label of EXPECTED_HEADERS) {
            expect(screen.getByText(label)).not.toBeNull();
        }

        expect(screen.getByText('alpha')).not.toBeNull();
        expect(screen.getByText('beta')).not.toBeNull();
        expect(container.querySelector('thead')?.className).toContain('sticky');
        expect(container.querySelector('[data-id="com.demo.Test.alpha#11"]')).not.toBeNull();
        expect(container.querySelector('[data-id="beta"]')).not.toBeNull();
    });

    it('invokes onSortToggle with the clicked column key', () => {
        const onSortToggle = vi.fn();
        render(
            <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/methods']}>
                <MethodsTable
                    methods={[seedMethod()]}
                    sort={{key: 'compileId', direction: 'asc'}}
                    onSortToggle={onSortToggle}
                />
            </MemoryRouter>,
        );

        fireEvent.click(screen.getByText('Native Size'));
        expect(onSortToggle).toHaveBeenCalledWith('native_size');

        fireEvent.click(screen.getByText('Compiles'));
        expect(onSortToggle).toHaveBeenCalledWith('comp');
    });

    it('paginates when methods exceed 100 rows and hides pagination at or below 100', () => {
        const exactly100 = Array.from({length: 100}, (_, i) =>
            seedMethod({compileId: String(i + 1), methodName: `m${i}`}),
        );
        const {rerender} = render(
            <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/methods']}>
                <MethodsTable
                    methods={exactly100}
                    sort={{key: 'compileId', direction: 'asc'}}
                    onSortToggle={vi.fn()}
                />
            </MemoryRouter>,
        );
        expect(screen.queryByText(/Showing /)).toBeNull();

        const over100 = Array.from({length: 105}, (_, i) =>
            seedMethod({compileId: String(i + 1), methodName: `m${i}`}),
        );
        rerender(
            <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/methods']}>
                <MethodsTable
                    methods={over100}
                    sort={{key: 'compileId', direction: 'asc'}}
                    onSortToggle={vi.fn()}
                />
            </MemoryRouter>,
        );

        expect(screen.getByText('Showing 1–100 of 105')).not.toBeNull();
        expect(screen.getByText('1 / 2')).not.toBeNull();
        expect(screen.getByText('m0')).not.toBeNull();
        expect(screen.queryByText('m100')).toBeNull();

        const paginationBar = screen.getByText('Showing 1–100 of 105').parentElement!;
        const nextButton = paginationBar.querySelectorAll('button')[1];
        fireEvent.click(nextButton);
        expect(screen.getByText('Showing 101–105 of 105')).not.toBeNull();
        expect(screen.getByText('2 / 2')).not.toBeNull();
        expect(screen.queryByText('m0')).toBeNull();
        expect(screen.getByText('m100')).not.toBeNull();
        expect(screen.getByText('m104')).not.toBeNull();
    }, 15_000);
});
