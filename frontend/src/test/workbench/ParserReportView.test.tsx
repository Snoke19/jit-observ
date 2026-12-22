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
        expect(screen.getByText('Model classes (2)')).toBeTruthy();
        expect(screen.getByText('Logged class locations (2)')).toBeTruthy();
        expect(screen.getByText('Configured class locations')).toBeTruthy();
        expect(screen.getByText('/data/classes')).toBeTruthy();
        expect(screen.getByText('/data/sources')).toBeTruthy();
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

    describe('parser health (parseCompleted x hasParseError)', () => {
        const cases: Array<[boolean, boolean, string, string]> = [
            [true, false, 'Parsing completed without reported errors', 'bg-success/10'],
            [true, true, 'Parsing completed with errors', 'bg-destructive/10'],
            [false, false, 'Parsing incomplete; no errors reported', 'bg-warning/10'],
            [false, true, 'Parsing incomplete with errors', 'bg-destructive/10'],
        ];

        for (const [parseCompleted, hasParseError, message, toneClass] of cases) {
            it(`renders "${message}" for parseCompleted=${parseCompleted}, hasParseError=${hasParseError}`, () => {
                renderReport({parseCompleted, hasParseError});

                const title = screen.getByText(message);
                const banner = title.closest('.rounded-lg');

                expect(banner).not.toBeNull();
                expect(banner?.className).toContain(toneClass);
            });
        }

        it('shows the incomplete-log explanation inside the health banner', () => {
            renderReport({
                parseCompleted: false,
                hasParseError: false,
            });

            expect(screen.getByText('Parsing incomplete; no errors reported'),).toBeTruthy();
            expect(screen.getByText(/No completion marker was found in the log/),).toBeTruthy();
            expect(screen.queryByText('Parsing completed without reported errors'),).toBeNull();
        });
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
            loggedClassLocations: [],
            configuredClassLocations: [],
            configuredSourceLocations: [],
            modelClasses: [],
            parserWarnings: [],
            parserMessages: [],
        });

        expect(screen.getByText('No classes were registered in the parser model.')).toBeTruthy();
        expect(screen.getByText('No class locations were parsed from the log.')).toBeTruthy();
        expect(screen.getByText(/No class locations were configured for this parse/)).toBeTruthy();
        expect(screen.getByText(/No source locations were configured/)).toBeTruthy();
        expect(screen.getByText(/No diagnostics were reported/)).toBeTruthy();
        expect(screen.queryByText('Configured class locations (')).toBeNull();
    });

    it('separates configuration warnings from parser warnings without changing parser health', () => {
        renderReport({
            configurationWarnings: [
                'No class locations were configured; application classes may be unresolved.',
            ],
            parserWarnings: ['ClassNotFound during model building'],
            parserMessages: ['Adding configured classpath: /data/classes'],
        });

        expect(screen.getByText('Parsing completed without reported errors'),).toBeTruthy();
        expect(screen.getByText('Configuration warnings (1)')).toBeTruthy();
        expect(screen.getByText('No class locations were configured; application classes may be unresolved.')).toBeTruthy();
        expect(screen.getByText('Parser warnings (1)')).toBeTruthy();
        expect(screen.getByText('ClassNotFound during model building')).toBeTruthy();
    });

    it('keeps configuration warnings visible when the parser reports errors', () => {
        renderReport({
            hasParseError: true,
            parseErrors: ['Unexpected end of file'],
            configurationWarnings: [
                'JDK sources requested, but no readable src.zip was found.',
            ],
        });

        expect(screen.getByText('Parsing completed with errors')).toBeTruthy();
        expect(screen.getByText('Parse errors (1)')).toBeTruthy();
        expect(screen.getByText('Unexpected end of file')).toBeTruthy();
        expect(screen.getByText('Configuration warnings (1)')).toBeTruthy();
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
            hiddenClassWarningNeeded: true,
            hiddenClassWarning: 'Hidden class com.example.Hidden cannot be resolved.',
        });

        expect(screen.getByText(/Warning: Hidden class com\.example\.Hidden/),).toBeTruthy();
        expect(screen.getByText('Parsing completed without reported errors'),).toBeTruthy();
    });


    it('wraps long paths and class names instead of clipping them', () => {
        const longPath = String.raw`C:\Users\some\deeply\nested\application\directory\target\classes`;
        const longClassName = 'com.example.very.long.package.name.SomeVeryLongClassName';

        renderReport({
            loggedClassLocations: [longPath],
            modelClasses: [longClassName],
        });

        const parent = screen.getByText(
            String.raw`C:\Users\some\deeply\nested\application\directory\target`,
        );

        expect(parent.className).toContain('break-all');

        const classItem = screen.getByText(longClassName);

        expect(classItem.className).toContain('break-all');
    });


    it('classifies classes inside and outside the main-class package', () => {
        renderReport({
            modelClasses: [
                'com.observe.demo.Test',
                'com.observe.demo.Inner',
                'com.example.service.Helper',
                'java.lang.String',
            ],
        });

        expect(screen.getByRole('button', {name: /Main-class package/}),).toBeTruthy();
        expect(screen.getAllByText('Main-class package', {selector: 'span'}),).toHaveLength(2);
        expect(screen.getByText('com.example.service.Helper').closest('li')?.textContent,).toContain('Other');
        expect(screen.getByText('java.lang.String').closest('li')?.textContent,).toContain('Java platform');
        expect(screen.queryByText(/Application/)).toBeNull();
    });

    it('classifies JAR, ZIP, Maven JAR and other locations', () => {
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

        const rows: Array<[string, string]> = [
            ['application.jar', 'JAR'],
            ['application.ZIP', 'ZIP'],
            ['application.zip', 'ZIP'],
            ['library.jar', 'JAR'],
            ['library.zip', 'ZIP'],
            ['library-1.0.jar', 'Maven JAR'],
            ['classes', 'Other'],
        ];

        for (const [name, kind] of rows) {
            const rowText = screen.getByText(name).closest('li')?.textContent ?? '';

            expect(rowText, `${name} should be classified as ${kind}`).toContain(kind);
        }

        expect(screen.getByRole('button', {name: /ZIP/})).toBeTruthy();
        expect(screen.getByRole('button', {name: /Other/})).toBeTruthy();
    });
});
