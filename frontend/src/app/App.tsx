import {Outlet} from 'react-router';
import {Toaster} from '@/components/ui/toast.tsx';
import {TooltipProvider} from '@/components/ui/tooltip.tsx';

export default function App() {
    return (
        <Toaster>
            <TooltipProvider>
                <Outlet/>
            </TooltipProvider>
        </Toaster>
    );
}
