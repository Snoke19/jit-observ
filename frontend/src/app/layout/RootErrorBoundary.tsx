import {useNavigate} from 'react-router';
import {FolderOpen} from 'lucide-react';
import {PageContainer} from './PageContainer.tsx';
import {Button} from '@/components/ui/button.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';

export default function RootErrorBoundary() {
    const navigate = useNavigate();

    return (
        <PageContainer>
            <StatusPanel
                role="alert"
                action={
                    <Button onClick={() => navigate('/workspaces')}>
                        <FolderOpen data-icon="inline-start"/> Back to Workspaces
                    </Button>
                }
            >
                Unexpected application error.
            </StatusPanel>
        </PageContainer>
    );
}
