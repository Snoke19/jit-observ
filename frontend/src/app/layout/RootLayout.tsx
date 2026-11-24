import {Outlet, useNavigation} from 'react-router';
import {RouteBreadcrumb} from './RouteBreadcrumb.tsx';
import Topbar from './Topbar.tsx';

export default function RootLayout() {
    const navigation = useNavigation();

    return (
        <div className="flex h-dvh flex-col overflow-hidden bg-background text-sm text-foreground antialiased">
            <Topbar/>
            <main className="relative flex min-h-0 w-full flex-1 flex-col">
                {navigation.state === 'loading' && (
                    <div
                        role="progressbar"
                        aria-label="Loading page"
                        className="absolute inset-x-0 top-0 z-10 h-0.5 overflow-hidden bg-primary/20"
                    >
                        <div className="h-full w-1/3 animate-pulse bg-primary"/>
                    </div>
                )}
                <RouteBreadcrumb/>
                <Outlet/>
            </main>
        </div>
    );
}
