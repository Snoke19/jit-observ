import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import type {ParserInfo} from '@/lib/api/types.ts';
import type {ParserState} from '@/features/workbench/overview/sessionLoader.ts';
import {SessionOverviewView} from '@/features/workbench/overview/views/SessionOverviewView.tsx';

function seedParserInfo(overrides: Partial<ParserInfo> = {}): ParserInfo {
    return {
        logFile: 'hotspot.log',
        mainClass: 'com.observe.demo.Test',
        vmVersion: '17.0.20.1+10-LTS',
        parserName: 'JITWatch',
        parserVersion: '1.7.0',
        logFormat: 'HotSpot LogCompilation',
        jdkMajorVersion: 21,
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
            sessionId="session-1"
            session={null}
            parser={parser}
        />,
    );
}

afterEach(cleanup);

describe('SessionOverviewView parser report', () => {
    it('renders a populated report with all sections and counts', () => {
        renderReport();

        expect(screen.getByText('At a glance')).toBeTruthy();
        expect(screen.getByText('Diagnostics')).toBeTruthy();
        expect(screen.getByText('Log source and JVM')).toBeTruthy();
        expect(screen.getByText('Classes and locations')).toBeTruthy();

        expect(screen.getByText('55')).toBeTruthy();
        expect(screen.getByText('Logged class locations (2)')).toBeTruthy();
        expect(screen.getByText('JITWatch 1.7.0')).toBeTruthy();
    });

    it('shows the unavailable notice when parser info is not loaded', () => {
        const parser: ParserState = {status: 'unavailable'};

        render(
            <SessionOverviewView sessionId="session-1" session={null} parser={parser}/>,
        );

        expect(
            screen.getByText(/Parser info becomes available/),
        ).toBeTruthy();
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
        expect(screen.getAllByText('—')).toHaveLength(3);
        expect(screen.getByText('-', {exact: true})).toBeTruthy();

        cleanup();

        renderReport({baseTimestamp: -5});
        expect(screen.getByText('-', {exact: true})).toBeTruthy();
    });

    it('renders a dash for an unknown JDK major version', () => {
        renderReport({
            jdkMajorVersion: 0,
            logFile: null,
            mainClass: null,
            vmVersion: null,
        });

        const rowText = () =>
            screen.getByText('JDK major version').closest('div')?.textContent ?? '';

        expect(rowText()).toContain('—');
        expect(rowText()).not.toContain('0');

        cleanup();

        renderReport({jdkMajorVersion: 21});

        expect(rowText()).toContain('21');
        expect(rowText()).not.toContain('—');
    });

    it('renders contextual notes for empty class and location lists', () => {
        renderReport({
            warnings: [],
            parserMessages: [],
        });

        expect(screen.getByText('No class locations were parsed from the log.')).toBeTruthy();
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
