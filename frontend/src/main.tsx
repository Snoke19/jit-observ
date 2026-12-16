import {StrictMode} from 'react';
import {createRoot} from 'react-dom/client';
import {createBrowserRouter, RouterProvider} from 'react-router';
import {appRoutes} from './app/router.tsx';
import './index.css';

if (import.meta.env.DEV) {
    const {scan} = await import('react-scan');
    scan({enabled: true});
}

createRoot(document.getElementById('root')!).render(
    <StrictMode>
        <RouterProvider router={createBrowserRouter(appRoutes())}/>
    </StrictMode>,
)
