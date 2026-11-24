import {Hourglass, RotateCcw} from 'lucide-react';
import {Button} from '@/components/ui/button.tsx';

type ReportUnavailableNoticeProps = {
    message: string;
    onRetry?: () => void;
};

export default function ReportUnavailableNotice({message, onRetry}: ReportUnavailableNoticeProps) {
    return (
        <div role="status"
             className="flex items-start gap-2 rounded-lg bg-muted/40 p-4 text-sm text-muted-foreground">
            <Hourglass aria-hidden="true" size={18} className="mt-0.5 shrink-0"/>
            <div className="flex min-w-0 flex-col gap-2">
                <p>{message}</p>
                {onRetry && (
                    <Button type="button" variant="outline" size="sm" className="self-start" onClick={onRetry}>
                        <RotateCcw data-icon="inline-start"/> Retry
                    </Button>
                )}
            </div>
        </div>
    );
}
