export type AnalysisSection = {
    id: string;
    label: string;
    path: string | null;
    hint: string;
};

export const ANALYSIS_SECTIONS: readonly AnalysisSection[] = [
    {
        id: 'overview',
        label: 'Overview',
        path: '',
        hint: 'Log, JVM and parser report',
    },
    {
        id: 'methods',
        label: 'Compiled Methods',
        path: 'methods',
        hint: 'Methods with their compilations',
    }
];

export function sectionHref(section: AnalysisSection, sessionBase: string): string | null {
    if (section.path === null) {
        return null;
    }
    return section.path === '' ? sessionBase : `${sessionBase}/${section.path}`;
}
