export type AnalysisSection = {
    id: string;
    label: string;
    path: string;
};

export const ANALYSIS_SECTIONS: readonly AnalysisSection[] = [
    {
        id: 'overview',
        label: 'Overview',
        path: '',
    },
    {
        id: 'methods',
        label: 'Compiled Methods',
        path: 'methods',
    },
    {
        id: 'timeline',
        label: 'Compilation Timeline',
        path: 'compilation-timeline',
    },
    {
        id: 'histogram',
        label: 'Histogram',
        path: 'histogram',
    },
    {
        id: 'free-code-cache',
        label: 'Free Code Cache',
        path: 'free-code-cache',
    },
];

export function sectionHref(section: AnalysisSection, sessionBase: string): string {
    return section.path === '' ? sessionBase : `${sessionBase}/${section.path}`;
}
