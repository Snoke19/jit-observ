import {NavLink} from 'react-router';
import {Activity, Braces, ChartNoAxesCombined, GitMerge, type LucideIcon, Undo2,} from 'lucide-react';
import {cn} from 'cn';
import {sessionPath} from '@/features/sessions/sessionPath.ts';
import {ANALYSIS_SECTIONS, type AnalysisSection} from '../analysis-sections.ts';

type AnalysisSidebarProps = {
    workspaceId: string;
    sessionId: string;
    sessionName: string;
};

const SECTION_ICONS: Record<string, LucideIcon> = {
    overview: ChartNoAxesCombined,
    methods: Braces,
    timeline: Activity,
    inlining: GitMerge,
    deoptimization: Undo2,
};

export function AnalysisSidebar({workspaceId, sessionId, sessionName}: AnalysisSidebarProps) {
    const sessionBase = sessionPath(workspaceId, sessionId);

    return (
        <aside aria-label="Session analysis"
               className="flex shrink-0 flex-col gap-3 border-b bg-card px-3 py-3 lg:w-57 lg:border-r lg:border-b-0">
            <p className="truncate text-xs font-semibold text-foreground" title={sessionName}>
                {sessionName}
            </p>
            <nav>
                <ul className="flex gap-1 overflow-x-auto lg:flex-col lg:gap-0.5 lg:overflow-visible">
                    {ANALYSIS_SECTIONS.map((section) => (
                        <li key={section.id} className="shrink-0 lg:shrink">
                            <SectionLink section={section} base={sessionBase}/>
                        </li>
                    ))}
                </ul>
            </nav>
        </aside>
    );
}

function SectionLink({section, base}: { section: AnalysisSection; base: string }) {
    const Icon = SECTION_ICONS[section.id] ?? ChartNoAxesCombined;
    const to = section.path === null ? null : section.path === '' ? base : `${base}/${section.path}`;

    if (to === null) {
        return (
            <span
                className="flex cursor-not-allowed items-center gap-2 rounded-lg px-2.5 py-1.5 text-muted-foreground/60 lg:gap-2.5"
                title={`${section.label} — not implemented yet`}>
                <Icon size={15}/>
                <span className="text-sm whitespace-nowrap">{section.label}</span>
                <span className="font-mono text-[10px] tracking-wider uppercase">
                    {section.hint}
                </span>
            </span>
        );
    }

    return (
        <NavLink to={to}
                 end={section.path === ''}
                 className={({isActive}) =>
                     cn('flex items-center gap-2 rounded-lg px-2.5 py-1.5 text-muted-foreground transition-colors ' +
                         'hover:bg-accent/60 hover:text-foreground lg:gap-2.5',
                         isActive && 'bg-accent text-accent-foreground hover:bg-accent hover:text-accent-foreground',
                     )
                 }>
            <Icon size={15}/>
            <span className="text-sm whitespace-nowrap">{section.label}</span>
        </NavLink>
    );
}
