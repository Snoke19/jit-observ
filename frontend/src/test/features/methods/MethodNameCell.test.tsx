import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodNameCell} from '@/features/workbench/methods/components/MethodNameCell.tsx';
import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';

type CellProps = {
    returnTypeName?: string | null;
    paramTypeNames?: string[] | null;
    methodName?: string;
    signature?: string | null;
    kind?: CompilationKind | null;
    compiler?: Compiler | null;
};

function renderCell({
                        returnTypeName = 'int',
                        paramTypeNames = ['int', 'String'],
                        methodName = 'compute',
                        signature = 'com.demo.Alpha',
                        kind = null,
                        compiler = null,
                    }: CellProps = {}) {
    render(
        <MethodNameCell
            returnTypeName={returnTypeName}
            paramTypeNames={paramTypeNames}
            methodName={methodName}
            signature={signature}
            kind={kind}
            compiler={compiler}
        />,
    );
}

describe('MethodNameCell signature styling', () => {
    afterEach(cleanup);

    it('styles the method name with the neutral sig-method token', () => {
        renderCell();
        const name = screen.getByText('compute');
        expect(name.className).toContain('text-sig-method');
        expect(name.className).toContain('font-semibold');
        expect(name.className).not.toContain('text-sig-name');
        expect(name.className).not.toContain('text-sig-type');
        expect(name.className).not.toContain('text-sig-class');
    });

    it('styles return and parameter types with the same teal token', () => {
        renderCell();

        for (const typeText of screen.getAllByText('int')) {
            expect(typeText.className).toBe('text-sig-type');
        }

        expect(screen.getByText('String').className).toBe('text-sig-type');
    });

    it('omits the parentheses when the parameter list is unknown', () => {
        renderCell({returnTypeName: null, paramTypeNames: null});

        expect(screen.getByText('compute')).not.toBeNull();
        expect(screen.queryByText('null')).toBeNull();
        expect(screen.queryByText('(')).toBeNull();
        expect(screen.queryByText(')')).toBeNull();
    });

    it('styles the declaring class with the secondary neutral token, distinguished by weight', () => {
        renderCell();
        const cls = screen.getByText('Alpha');
        expect(cls.className).toBe('text-sig-class font-medium');
        expect(cls.className).not.toContain('text-sig-type');
    });

    it('keeps package and punctuation muted through the centralized API (no opacity reduction)', () => {
        renderCell();

        const pkg = screen.getByText('com.demo.');
        expect(pkg.className).toBe('text-sig-package');
        expect(pkg.className).not.toContain('/70');
        for (const punct of ['(', ')', ',']) {
            expect(screen.getByText(punct).className).toBe('text-sig-punctuation');
        }
        expect(screen.getByText(/└─/).className).toBe('text-sig-punctuation');
    });

    it('hides the constructor return type and builds its title with the shared formatter', () => {
        renderCell({methodName: '<init>', returnTypeName: 'void', paramTypeNames: ['int']});

        expect(screen.getByText('<init>').closest('[title]')!.getAttribute('title')).toBe('<init>(int)');
        expect(screen.queryByText('void')).toBeNull();
    });

    it('omits the invented parameter list from the title and cell when parameters are unknown', () => {
        renderCell({paramTypeNames: null});

        expect(screen.getByText('compute').closest('[title]')!.getAttribute('title')).toBe('int compute');
        expect(screen.queryByText('(')).toBeNull();
    });

    it('keeps the signature tooltip and kind chip behavior intact', () => {
        renderCell({kind: 'OSR', compiler: 'C1'});
        expect(screen.getByText('com.demo.').closest('p')!.getAttribute('title')).toBe('com.demo.Alpha.compute');

        const chip = screen.getByText('OSR');
        expect(chip.className).toContain('bg-compiler-c1-deep/10');
        expect(chip.getAttribute('title')).toBe('Last compilation kind: On-stack replacement compilation (C1)');
    });
});
