import ListStatus from '@/components/common/status-panel/ListStatus.tsx';
import Topbar from './Topbar.tsx';

export default function RootFallback() {
    return (
        <div className="flex h-dvh flex-col overflow-hidden bg-background text-sm text-foreground antialiased">
            <Topbar/>
            <main className="relative flex min-h-0 w-full flex-1 flex-col">
                <div className="flex min-h-0 flex-1 items-center justify-center p-4">
                    <ListStatus status={{state: 'loading', loadingText: 'Loading...'}}/>
                </div>
            </main>
        </div>
    );
}
