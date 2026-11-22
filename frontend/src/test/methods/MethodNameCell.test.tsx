import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodNameCell} from '@/features/workbench/methods/components/MethodNameCell.tsx';
import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';

type CellProps = {
    returnTypeName?: string;
    paramTypeNames?: string[];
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

    it('styles the declaring class with the violet token, distinct from types', () => {
        renderCell();
        const cls = screen.getByText('Alpha');
        expect(cls.className).toContain('text-sig-class');
        expect(cls.className).not.toContain('text-sig-type');
    });

    it('keeps package and punctuation at full muted-foreground (no opacity reduction)', () => {
        renderCell();

        const pkg = screen.getByText('com.demo.');
        expect(pkg.className).toBe('');
        const paragraph = pkg.closest('p')!;
        expect(paragraph.className).toContain('text-muted-foreground');
        expect(paragraph.className).not.toContain('/70');
        for (const punct of ['(', ')', ',']) {
            expect(screen.getByText(punct).className).toBe('text-muted-foreground');
        }
    });

    it('keeps the signature tooltip and kind chip behavior intact', () => {
        renderCell({kind: 'OSR', compiler: 'C1'});
        expect(screen.getByText('com.demo.').closest('p')!.getAttribute('title')).toBe('com.demo.Alpha.compute');

        const chip = screen.getByText('OSR');
        expect(chip.className).toContain('bg-compiler-c1-deep/10');
        expect(chip.getAttribute('title')).toBe('Last compilation kind: On-stack replacement compilation (C1)');
    });
});
