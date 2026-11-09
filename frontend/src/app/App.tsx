import {Toaster} from '@/components/ui/toast.tsx';
import {AppRoutes} from './routes.tsx';

/** Application root: global providers around the route tree. */
export default function App() {
    return (
        <Toaster>
            <AppRoutes/>
        </Toaster>
    );
}
