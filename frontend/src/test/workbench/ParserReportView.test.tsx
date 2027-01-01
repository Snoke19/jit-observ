import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompiledMethodsStatistics, ParserInfo} from '@/lib/api/types.ts';
import type {ParserState} from '@/features/workbench/overview/sessionLoader.ts';
import {SessionOverviewView} from '@/features/workbench/overview/views/SessionOverviewView.tsx';

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function seedStatistics(overrides: Partial<CompiledMethodsStatistics> = {}): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 17,
        compilationCount: 29,
        emittedCount: 18,
        failedCount: 3,
        staleCount: 2,
        compilersCount: {C1: 12, C2: 7},
        compilationKindsCount: {OSR: 4, AOT: 2},
        levelsCount: {LEVEL_1: 5, LEVEL_4: 10},
        nativeBytesKnown: 2048,
        ...overrides,
    };
}

function seedParserInfo(overrides: Partial<ParserInfo> = {}): ParserInfo {
    return {
        logFile: 'hotspot.log',
        mainClass: 'com.observe.demo.Test',
        vmVersion: '17.0.20.1+10-LTS',
        vmVersionInfo: null,
        parserName: 'JITWatch',
        parserVersion: '1.7.0',
        logFormat: 'HotSpot LogCompilation',
        baseTimestamp: 1_736_000_000_000,
        parseCompleted: true,
        headerLines: 3,
        classLoaderLines: 2,
        compilationLines: 10,
        assemblyLines: 40,
        totalClassifiedLines: 55,
        loggedClassLocationsCount: 1,
        warnings: [],
        modelClassesCount: 2,
        parseErrors: [],
        parserMessages: [],
        ...overrides,
    };
}

function renderReport(overrides: Partial<ParserInfo> = {}) {
    const parser: ParserState = {
        status: 'success',
        info: seedParserInfo(overrides),
    };

    return render(
        <SessionOverviewView
            workspaceId="workspace-1"
            sessionId="session-1"
            session={null}
            parser={parser}
        />,
    );
}

function statValue(label: string): string | undefined {
    return screen.getByText(label, {exact: true}).closest('.rounded-lg')?.querySelector('p')?.textContent ?? undefined;
}

beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse(seedStatistics()))));
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

describe('SessionOverviewView parser report', () => {
    it('renders a populated report with all sections and counts', async () => {
        renderReport();

        expect(await screen.findByText('Compiler distribution')).toBeTruthy();
        expect(screen.getByText('Classified lines')).toBeTruthy();
        expect(screen.getByText('Diagnostics')).toBeTruthy();
        expect(screen.getByText('Log source and JVM')).toBeTruthy();

        expect(screen.getByText('55')).toBeTruthy();
        expect(screen.getByText('JITWatch 1.7.0')).toBeTruthy();
        expect(statValue('Compiled methods')).toBe('17');
        expect(statValue('Compilation attempts')).toBe('29');
        expect(statValue('Emitted compilations')).toBe('18');
        expect(statValue('Failed compilations')).toBe('3');
        expect(statValue('Stale compilations')).toBe('2');
        expect(screen.getByText('Compiler distribution')).toBeTruthy();
        expect(screen.getByText('12 C1').className).toContain('text-compiler-c1');
        expect(screen.getByText('7 C2').className).toContain('text-compiler-c2');
        expect(screen.getByText('Compilation kind distribution')).toBeTruthy();
        expect(screen.getByText('4 OSR').className).toContain('text-muted-foreground');
        expect(screen.getByText('2 AOT').className).toContain('text-compiler-aot');
        expect(screen.getByText('Compilation level distribution')).toBeTruthy();
        expect(screen.getByText('5 L1').className).toContain('text-level-1');
        expect(screen.getByText('10 L4').className).toContain('text-level-4');
        expect(screen.getByText('Logged class locations')).toBeTruthy();
        expect(screen.getByText('Main class')).toBeTruthy();
        expect(screen.getByText('HotSpot LogCompilation')).toBeTruthy();
    });

    it('shows the unavailable notice when parser info is not loaded', () => {
        const parser: ParserState = {status: 'unavailable'};

        render(
            <SessionOverviewView workspaceId="workspace-1" sessionId="session-1" session={null} parser={parser}/>,
        );

        expect(
            screen.getByText(/Parser info becomes available/),
        ).toBeTruthy();
    });

    it('shows zero counters and does not invent empty distribution categories', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse(seedStatistics({
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            failedCount: 0,
            staleCount: 0,
            compilersCount: {},
            compilationKindsCount: {},
            levelsCount: {},
        })))));

        renderReport({loggedClassLocationsCount: 0});

        expect(await screen.findByText('Compiler distribution')).toBeTruthy();
        expect(statValue('Compiled methods')).toBe('0');
        expect(statValue('Compilation attempts')).toBe('0');
        expect(statValue('Emitted compilations')).toBe('0');
        expect(statValue('Failed compilations')).toBe('0');
        expect(statValue('Stale compilations')).toBe('0');
        expect(screen.getAllByText('No recorded compilation classifications')).toHaveLength(3);
        expect(screen.queryByText('C1')).toBeNull();
        expect(screen.queryByText('OSR')).toBeNull();
        expect(screen.queryByText('L1')).toBeNull();
        expect(screen.queryByText('class path')).toBeNull();
        expect(screen.getByText('0 logged class locations')).toBeTruthy();
    });

    it('keeps the rest of Overview visible when compilation statistics fail', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(jsonResponse({
            code: 'INTERNAL_ERROR',
            message: 'statistics unavailable',
        }, 500))));

        renderReport({
            parseErrors: ['Malformed compilation record'],
            warnings: ['Classpath entry was unreadable.'],
        });

        expect(await screen.findByText('JIT compilation statistics are unavailable.')).toBeTruthy();
        expect(screen.getByText('Log source and JVM')).toBeTruthy();
        expect(screen.getByText('hotspot.log')).toBeTruthy();
        expect(screen.getByText('Diagnostics')).toBeTruthy();
        expect(screen.getByText('Malformed compilation record')).toBeTruthy();
        expect(screen.getByText('Classpath entry was unreadable.')).toBeTruthy();
        expect(screen.queryByText(/Failed to load parser info/)).toBeNull();
    });

    it('formats the base timestamp without exposing raw milliseconds', () => {
        renderReport();

        expect(screen.getByText('Base timestamp')).toBeTruthy();

        expect(screen.getByText('2025-01-04 09:13')).toBeTruthy();
        expect(screen.queryByText(/ms\)/)).toBeNull();
    });

    it('renders a dash for an absent timestamp and missing metadata', () => {
        renderReport({
            baseTimestamp: 0,
            logFile: null,
            mainClass: null,
            vmVersion: null,
        });

        expect(screen.getByText('Base timestamp')).toBeTruthy();
        expect(screen.getAllByText('—')).toHaveLength(4);
        expect(screen.getByText('-', {exact: true})).toBeTruthy();

        cleanup();

        renderReport({baseTimestamp: -5});
        expect(screen.getByText('-', {exact: true})).toBeTruthy();
    });

    it('renders the JVM version and a dash when it is absent', () => {
        renderReport({vmVersion: null});

        const rowText = () =>
            screen.getByText('JVM version').closest('div')?.textContent ?? '';

        expect(rowText()).toContain('—');

        cleanup();

        renderReport();

        expect(rowText()).toContain('17.0.20.1+10-LTS');
        expect(rowText()).not.toContain('—');
    });

    it('renders additional JVM version information', () => {
        renderReport({vmVersionInfo: 'Eclipse Adoptium'});

        const rowText = screen.getByText('JVM info').closest('div')?.textContent ?? '';
        expect(rowText).toContain('Eclipse Adoptium');
    });

    it('renders a note when no diagnostics were reported', () => {
        renderReport({
            warnings: [],
            parserMessages: [],
        });

        expect(screen.getByText(/No diagnostics were reported/)).toBeTruthy();
    });

    it('shows application and parser warnings together', () => {
        renderReport({
            warnings: [
                'No class locations were configured; application classes may be unresolved.',
                'ClassNotFound during model building',
            ],
            parserMessages: ['Adding configured classpath: /data/classes'],
        });

        expect(screen.getByText('Parsing completed without reported errors'),).toBeTruthy();
        expect(screen.getByText('Warnings (2)')).toBeTruthy();
        expect(screen.getByText('No class locations were configured; application classes may be unresolved.')).toBeTruthy();
        expect(screen.getByText('ClassNotFound during model building')).toBeTruthy();
    });

    it('keeps configuration warnings visible when the parser reports errors', () => {
        renderReport({
            parseErrors: ['Unexpected end of file'],
            warnings: [
                'JDK sources requested, but no readable src.zip was found.',
            ],
        });

        expect(screen.getByText('Parsing completed with errors')).toBeTruthy();
        expect(screen.getByText('Parse errors (1)')).toBeTruthy();
        expect(screen.getByText('Unexpected end of file')).toBeTruthy();
        expect(screen.getByText('Warnings (1)')).toBeTruthy();
    });

    it('keeps diagnostic counters visible and displays informational parser messages', () => {
        renderReport({
            parserMessages: [
                'Adding configured classpath: /data/classes',
                'Parsing hotspot.log',
            ],
        });

        const messagesLabel = screen.getByText('Parser messages', {exact: true});
        const statValue = messagesLabel.closest('.rounded-lg')?.querySelector('p');

        expect(statValue?.textContent).toBe('2');

        expect(screen.getByText('Parser messages (2)')).toBeTruthy();
        expect(screen.getByText('Adding configured classpath: /data/classes')).toBeTruthy();
        expect(screen.getByText('Parsing hotspot.log')).toBeTruthy();
    });

    it('surfaces the hidden-class warning without treating it as a parse error', () => {
        renderReport({
            warnings: ['Hidden class com.example.Hidden cannot be resolved.'],
        });

        expect(screen.getByText('Hidden class com.example.Hidden cannot be resolved.')).toBeTruthy();
        expect(screen.getByText('Parsing completed without reported errors'),).toBeTruthy();
    });
});
