import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {createMemoryRouter, MemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodRow} from '@/features/workbench/methods/components/MethodRow.tsx';
import type {CompiledMethod} from '@/lib/api/types.ts';

const LIST_PATH = '/workspaces/ws-1/sessions/sess-1/methods';
const METHOD_PATH = `${LIST_PATH}/method-7`;

function method(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    return {
        methodId: 'method-7',
        compileId: '7',
        methodName: 'runLoop',
        signature: 'com.observe.demo.Worker',
        returnTypeName: 'void',
        paramTypeNames: [],
        lastCompiler: 'C1',
        lastCompilationKind: 'OSR',
        lastLevel: 'LEVEL_3',
        iicount: 15000,
        nativeSize: 1024,
        queuedMillis: 1000,
        compileStartMillis: 1500,
        methodEmitMillis: 2000,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C1', compilationKind: 'OSR'}],
        ...overrides,
    };
}

describe('MethodRow classification rendering', () => {
    afterEach(cleanup);

    // The row reads the router (full-row navigation), so it renders inside one.
    function renderClassificationRow(overrides: Partial<CompiledMethod> = {}) {
        render(<MemoryRouter><MethodRow method={method(overrides)} destination={METHOD_PATH}/></MemoryRouter>);
    }

    it('renders OSR as the deep step of the compiler family in both badge and segment', () => {
        renderClassificationRow();

        const compilerBadge = screen.getByText('C1');
        expect(compilerBadge.className).toContain('bg-compiler-c1/10');
        expect(compilerBadge.className).toContain('text-compiler-c1');

        const kindChip = screen.getByText('OSR');
        expect(kindChip.className).toContain('bg-compiler-c1-deep/10');
        expect(kindChip.className).toContain('text-compiler-c1-deep');
        expect(kindChip.getAttribute('title')).toBe('Last compilation kind: On-stack replacement compilation (C1)');

        expect(screen.getByText('C1 OSR').closest('div')!.className).toContain('bg-compiler-c1-deep');

        const levelChip = screen.getByText('L3');
        expect(levelChip.className).toContain('bg-level-3/10');
        expect(levelChip.className).toContain('text-level-3');
        expect(levelChip.className).not.toContain('compiler-');
        expect(levelChip.getAttribute('title')).toBe('Level 3 — C1, full profiling');
    });

    it('renders a compiler-less stub kind in the stub family and N/A for the compiler', () => {
        renderClassificationRow({
            lastCompiler: null,
            lastCompilationKind: 'C2N',
            lastLevel: null,
            iicount: null,
            compilerCounts: [{compiler: null, compilationKind: 'C2N'}],
        });

        expect(screen.getAllByText('N/A').length).toBe(3);

        const levelFallback = screen.getAllByText('N/A')[1];
        expect(levelFallback.className).toContain('bg-muted/50');
        expect(levelFallback.getAttribute('title')).toBe('No compilation level recorded');

        const chipAndSegment = screen.getAllByText('C2N');
        expect(chipAndSegment.length).toBe(2);
        for (const el of chipAndSegment) {
            expect(el.className.includes('bg-compiler-stub/10') || el.closest('div')!.className.includes('bg-compiler-stub'))
                .toBe(true);
        }
    });
});

describe('MethodRow measurement cell tooltips', () => {
    afterEach(cleanup);

    it('tooltip matches visible formatted value with ms suffix for time measurements', () => {
        render(<MemoryRouter><MethodRow method={method({
            queuedMillis: 1250.5,
            compileStartMillis: 1500,
            methodEmitMillis: 2000,
            nativeSize: 1024,
        })} destination={METHOD_PATH}/></MemoryRouter>);

        // The queued measurement cell shows "1,250.5 ms" with matching tooltip
        const queuedCell = screen.getByText('1,250.5 ms');
        expect(queuedCell.getAttribute('title')).toBe('1,250.5 ms');

        // The compile start cell shows "1,500 ms" with matching tooltip
        const startCell = screen.getByText('1,500 ms');
        expect(startCell.getAttribute('title')).toBe('1,500 ms');

        // The method emit cell shows "2,000 ms" with matching tooltip
        const emitCell = screen.getByText('2,000 ms');
        expect(emitCell.getAttribute('title')).toBe('2,000 ms');
    });

    it('tooltip matches visible formatted value for non-time measurements', () => {
        render(<MemoryRouter><MethodRow method={method({nativeSize: 1024})} destination={METHOD_PATH}/></MemoryRouter>);

        // The native size cell shows "1.0 KB" with matching tooltip
        const nativeCell = screen.getByText('1.0 KB');
        expect(nativeCell.getAttribute('title')).toBe('1.0 KB');
    });

    it('null measurement cells have no tooltip', () => {
        render(<MemoryRouter><MethodRow method={method({
            queuedMillis: null,
            compileStartMillis: null,
            methodEmitMillis: null,
            nativeSize: null,
        })} destination={METHOD_PATH}/></MemoryRouter>);

        const naCells = screen.getAllByText('N/A');
        for (const cell of naCells) {
            const container = cell.closest('div');
            if (container) {
                expect(container.getAttribute('title')).toBeNull();
            }
        }
    });
});

describe('MethodRow navigation', () => {
    afterEach(cleanup);

    function renderNavigableRow() {
        const router = createMemoryRouter([
            {
                path: LIST_PATH,
                element: <table>
                    <tbody><MethodRow method={method()} destination={METHOD_PATH}/></tbody>
                </table>,
            },
            {path: METHOD_PATH, element: <p>method details reached</p>},
        ], {initialEntries: [LIST_PATH]});
        render(<RouterProvider router={router}/>);
    }

    it('opens the method details from a plain cell click', async () => {
        renderNavigableRow();

        const row = screen.getByText('runLoop').closest('tr');
        if (!row) throw new Error('method row not found');
        // The first cell (compile id) carries no controls, so the click must
        // fall through to the row.
        fireEvent.click(row.querySelectorAll('td')[0]);

        expect(await screen.findByText('method details reached')).not.toBeNull();
    });
});
