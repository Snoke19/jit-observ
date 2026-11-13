import {Outlet} from 'react-router';
import Topbar from './Topbar.tsx';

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
