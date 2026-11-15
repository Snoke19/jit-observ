import {Outlet} from 'react-router';
import {Toaster} from '@/components/ui/toast.tsx';

export default function App() {
    return (
        <Toaster>
            <Outlet/>
        </Toaster>
    );
}
