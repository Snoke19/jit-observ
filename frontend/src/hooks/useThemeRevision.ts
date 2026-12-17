import {useEffect, useState} from "react";

export function useThemeRevision(): number {
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setRevision(r => r + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    return revision;
}