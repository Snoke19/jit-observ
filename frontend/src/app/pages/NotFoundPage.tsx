import {FolderOpen} from 'lucide-react';
import {useNavigate} from 'react-router';
import {PageContainer} from '../layout/PageContainer.tsx';
import {Button} from '@/components/ui/button.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';

export default function NotFoundPage() {
    const navigate = useNavigate();

    return (
        <PageContainer>
            <StatusPanel
                action={
                    <Button onClick={() => navigate('/workspaces')}>
                        <FolderOpen data-icon="inline-start"/> Back to Workspaces
                    </Button>
                }
            >
                Page not found.
            </StatusPanel>
        </PageContainer>
    );
}
