import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import type {ParserInfo} from '@/lib/api';
import {ParserReportView} from '@/features/workbench/views/ParserReportView.tsx';
import type {ParserState} from '@/features/workbench/hooks/useSessionWorkbench.ts';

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
        loggedClassLocations: ['/app/classes', 'lib/app.jar'],
        configuredClassLocations: ['/data/classes'],
        configuredSourceLocations: ['/data/sources'],
        configurationWarnings: [],
        modelClasses: ['com.observe.demo.Test', 'java.lang.String'],
        hasParseError: false,
        hiddenClassWarningNeeded: false,
        hiddenClassWarning: null,
        parseErrors: [],
        parserWarnings: [],
        parserMessages: [],
        ...overrides,
    };
}

function renderReport(overrides: Partial<ParserInfo> = {}) {
    const parser: ParserState = {status: 'success', info: seedParserInfo(overrides)};
    render(<ParserReportView parser={parser}/>);
}

afterEach(() => {
    cleanup();
});

describe('ParserReportView', () => {
    it('renders a populated report with all sections and counts', () => {
        renderReport();

        expect(screen.getByText('At a glance')).not.toBeNull();
        expect(screen.getByText('Diagnostics')).not.toBeNull();
        expect(screen.getByText('Log source and JVM')).not.toBeNull();
        expect(screen.getByText('Classes and locations')).not.toBeNull();

        // Backend-supplied total, not a recomputed sum.
        expect(screen.getByText('55')).not.toBeNull();
        expect(screen.getByText('Model classes (2)')).not.toBeNull();
        expect(screen.getByText('Logged class locations (2)')).not.toBeNull();
        expect(screen.getByText('Configured class locations')).not.toBeNull();
        expect(screen.getByText('/data/classes')).not.toBeNull();
        expect(screen.getByText('/data/sources')).not.toBeNull();
        expect(screen.getByText('JITWatch 1.7.0')).not.toBeNull();
    });

    it('shows the unavailable notice when parser info is not loaded', () => {
        render(<ParserReportView parser={{status: 'unavailable'}}/>);

        expect(screen.getByText(/Parser info becomes available/)).not.toBeNull();
    });

    describe('parser health (parseCompleted x hasParseError)', () => {
        const cases: Array<[boolean, boolean, string, string]> = [
            [true, false, 'Parsing completed without reported errors', 'bg-success/10'],
            [true, true, 'Parsing completed with errors', 'bg-destructive/10'],
            [false, false, 'Parsing incomplete; no errors reported', 'bg-warning/10'],
            [false, true, 'Parsing incomplete with errors', 'bg-destructive/10'],
        ];

        for (const [parseCompleted, hasParseError, message, toneClass] of cases) {
            it(`renders "${message}" for parseCompleted=${parseCompleted}, hasParseError=${hasParseError}`,
                () => {
                    renderReport({parseCompleted, hasParseError});

                    const title = screen.getByText(message);
                    const banner = title.closest('.rounded-lg');
                    expect(banner).not.toBeNull();
                    expect(banner?.className).toContain(toneClass);
                });
        }

        it('does not show the old truncation notice as a separate block', () => {
            renderReport({parseCompleted: false, hasParseError: false});

            expect(screen.queryByText(/No completion marker was found in the log — it may be truncated/))
                .toBeNull();
        });

        it('does not show a clean-parse message when only hasParseError is false on an incomplete log',
            () => {
                renderReport({parseCompleted: false, hasParseError: false});

                expect(screen.queryByText('Parsing completed without reported errors')).toBeNull();
                expect(screen.getByText('Completion marker absent')).not.toBeNull();
            });
    });

    it('labels the epoch value as Base timestamp and formats it without raw milliseconds', () => {
        renderReport({baseTimestamp: 1_736_000_000_000});

        expect(screen.getByText('Base timestamp')).not.toBeNull();
        // Timezone pinned to America/New_York: 2025-01-04T14:13:20Z -> 09:13.
        expect(screen.getByText('2025-01-04 09:13')).not.toBeNull();
        expect(screen.queryByText(/ms\)/)).toBeNull();
    });

    it('renders an em-dash for absent (zero) and invalid (negative) timestamps', () => {
        renderReport({baseTimestamp: 0, logFile: null, mainClass: null, vmVersion: null});

        // One em-dash per the timestamp row plus one per null field.
        expect(screen.getAllByText('—').length).toBe(4);
        expect(screen.queryByText(/ms\)/)).toBeNull();

        cleanup();

        renderReport({baseTimestamp: -5});
        expect(screen.getAllByText('—').length).toBeGreaterThanOrEqual(1);
    });

    it('renders an em-dash for an unknown (zero) JDK major version and the value otherwise', () => {
        renderReport({jdkMajorVersion: 0, logFile: null, mainClass: null, vmVersion: null});

        const rowText = () => screen.getByText('JDK major version').closest('div')?.textContent ?? '';
        expect(rowText()).toContain('—');
        expect(rowText()).not.toContain('0');

        cleanup();

        renderReport({jdkMajorVersion: 21});
        expect(rowText()).toContain('21');
        expect(rowText()).not.toContain('—');
    });

    it('explains that model classes are registered names, not resolved classes', () => {
        renderReport();

        expect(screen.getByText(/Registration does not imply that bytecode or sources were resolved/))
            .not.toBeNull();
        // Nothing in the section claims successful resolution.
        expect(screen.queryByText(/successfully resolved/i)).toBeNull();
    });

    it('renders empty notes for empty location and model-class lists', () => {
        renderReport({
            loggedClassLocations: [],
            configuredClassLocations: [],
            configuredSourceLocations: [],
            modelClasses: [],
            parserWarnings: [],
            parserMessages: [],
        });

        expect(screen.getByText('No classes were registered in the parser model.')).not.toBeNull();
        expect(screen.getByText('No class locations were parsed from the log.')).not.toBeNull();
        expect(
            screen.getByText(/No class locations were configured for this parse/),
        ).not.toBeNull();
        expect(
            screen.getByText(/No source locations were configured/),
        ).not.toBeNull();
        // A clean report with nothing to show says so explicitly.
        expect(screen.getByText(/No diagnostics were reported/)).not.toBeNull();
        expect(screen.queryByText('Configured class locations (')).toBeNull();
    });

    it('separates configuration warnings from parser warnings without changing parser health', () => {
        renderReport({
            configurationWarnings: ['No class locations were configured; application classes may be unresolved.'],
            parserWarnings: ['ClassNotFound during model building'],
            parserMessages: ['Adding configured classpath: /data/classes'],
        });

        // Health reflects only the two parse flags — a clean parse stays clean.
        expect(screen.getByText('Parsing completed without reported errors')).not.toBeNull();
        expect(screen.getByText('Configuration warnings (1)')).not.toBeNull();
        expect(
            screen.getByText('No class locations were configured; application classes may be unresolved.'),
        ).not.toBeNull();
        expect(screen.getByText('Parser warnings (1)')).not.toBeNull();
        expect(screen.getByText('ClassNotFound during model building')).not.toBeNull();
    });

    it('keeps configuration warnings listed when the parser also reported errors', () => {
        renderReport({
            hasParseError: true,
            parseErrors: ['Unexpected end of file'],
            configurationWarnings: ['JDK sources requested, but no readable src.zip was found.'],
        });

        expect(screen.getByText('Parsing completed with errors')).not.toBeNull();
        expect(screen.getByText('Parse errors (1)')).not.toBeNull();
        expect(screen.getByText('Unexpected end of file')).not.toBeNull();
        expect(screen.getByText('Configuration warnings (1)')).not.toBeNull();
    });

    it('keeps diagnostic counters visible while informational messages stay collapsed', () => {
        renderReport({
            parserMessages: ['Adding configured classpath: /data/classes', 'Parsing hotspot.log'],
        });

        // Counter from the stat grid, found via its label so it cannot collide
        // with the class-loader line count.
        const messagesLabel = screen.getByText('Parser messages');
        const statValue = messagesLabel.closest('.rounded-lg')?.querySelector('p');
        expect(statValue?.textContent).toBe('2');

        const summary = screen.getByText('Parser messages (2)');
        const details = summary.closest('details');
        expect(details).not.toBeNull();
        // jsdom does not hide closed-details content from queries, so assert
        // collapsed state via the open attribute instead of queryByText.
        expect(details).toHaveProperty('open', false);

        fireEvent.click(summary);

        expect(details).toHaveProperty('open', true);
        expect(screen.getByText('Adding configured classpath: /data/classes')).not.toBeNull();
        expect(screen.getByText('Parsing hotspot.log')).not.toBeNull();
    });

    it('surfaces the hidden-class warning as a parser warning, not an error', () => {
        renderReport({
            hiddenClassWarningNeeded: true,
            hiddenClassWarning: 'Hidden class com.example.Hidden cannot be resolved.',
        });

        expect(screen.getByText(/Warning: Hidden class com\.example\.Hidden/)).not.toBeNull();
        expect(screen.getByText('Parsing completed without reported errors')).not.toBeNull();
    });

    it('wraps long paths and class names instead of clipping them', () => {
        const longPath = String.raw`C:\Users\some\deeply\nested\application\directory\target\classes`;
        renderReport({
            loggedClassLocations: [longPath],
            modelClasses: ['com.example.very.long.package.name.SomeVeryLongClassName'],
        });

        // The explorer splits each location into artifact name + parent path;
        // both halves carry the break-all wrap class.
        const parent = screen.getByText(String.raw`C:\Users\some\deeply\nested\application\directory\target`);
        expect(parent.className).toContain('break-all');

        const classItem = screen.getByText('SomeVeryLongClassName');
        expect(classItem.className).toContain('break-all');
    });

    it('labels the heuristic group "Main-class package" and classifies inside/outside it', () => {
        renderReport({
            modelClasses: [
                'com.observe.demo.Test', // main class itself
                'com.observe.demo.Inner', // same package as the main class
                'com.example.service.Helper', // different package: NOT a main-class-package class
                'java.lang.String', // platform class
            ],
        });

        // The group chip exists under the new name (heuristic is unchanged).
        expect(screen.getByRole('button', {name: /Main-class package/})).not.toBeNull();
        // Inside the main class's package -> "Main-class" badge.
        expect(screen.getAllByText('Main-class')).toHaveLength(2);
        // Outside it -> grouped per the existing rules, never as Main-class.
        expect(
            screen.getByText('Helper').closest('li')?.textContent,
        ).toContain('Other');
        expect(
            screen.getByText('String').closest('li')?.textContent,
        ).toContain('Java platform');
        // The old "Application" terminology is gone.
        expect(screen.queryByText(/Application/)).toBeNull();
    });

    it('classifies JAR, ZIP (case-insensitive), Maven JAR and directory locations', () => {
        renderReport({
            loggedClassLocations: [
                'application.jar',
                'application.ZIP',
                'application.zip',
                String.raw`C:\libs\library.jar`,
                String.raw`C:\libs\library.zip`,
                String.raw`C:\Users\developer\.m2\repository\com\example\library\1.0\library-1.0.jar`,
                String.raw`C:\project\classes`,
            ],
        });

        // Assert per row: the kind badge text sits in the same list item as the
        // location name (chip buttons share the label text, so scope to rows).
        const rows: Array<[string, string]> = [
            ['application.jar', 'JAR'],
            ['application.ZIP', 'ZIP'],
            ['application.zip', 'ZIP'],
            ['library.jar', 'JAR'],
            ['library.zip', 'ZIP'],
            ['library-1.0.jar', 'Maven JAR'],
            ['classes', 'Directory'],
        ];
        for (const [name, kind] of rows) {
            const rowText = screen.getByText(name).closest('li')?.textContent ?? '';
            expect(rowText, `${name} should be classified as ${kind}`).toContain(kind);
        }

        // Kind filter chips expose the new ZIP kind too.
        expect(screen.getByRole('button', {name: /ZIP/})).not.toBeNull();
    });
});
