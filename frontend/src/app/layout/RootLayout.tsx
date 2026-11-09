import {Outlet} from 'react-router';
import Topbar from './Topbar.tsx';

/**
 * The application frame ("shell"): top bar plus the routed content area.
 * Deliberately thin — it owns the viewport height and nothing else.
 * Scrolling and padding are each page's own decision (see PageContainer),
 * so full-height views like the session workbench can use every pixel.
 */
export default function RootLayout() {
    return (
        <div className="flex h-dvh flex-col overflow-hidden bg-background text-sm text-foreground antialiased">
            <Topbar/>
            <main className="relative flex min-h-0 w-full flex-1 flex-col">
                <Outlet/>
            </main>
        </div>
    );
}
