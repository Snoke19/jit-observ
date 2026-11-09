const LOCAL_TIMESTAMP_PATTERN = /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/;

/**
 * Renders a backend ISO-8601 instant in the browser's local timezone as
 * `YYYY-MM-DD HH:mm`. Backend values are absolute instants; only presentation
 * is localized. Already-formatted local strings pass through, and invalid input
 * is returned unchanged so bad hooks stays visible instead of becoming a
 * fabricated date.
 */
export function formatLocalTimestamp(isoOrFormatted: string): string {
    if (LOCAL_TIMESTAMP_PATTERN.test(isoOrFormatted)) {
        return isoOrFormatted;
    }

    const parsed = new Date(isoOrFormatted);
    if (Number.isNaN(parsed.getTime())) {
        return isoOrFormatted;
    }

    // Local getters are intentional: UTC instants are shown in the user's timezone.
    const yyyy = parsed.getFullYear();
    const mm = String(parsed.getMonth() + 1).padStart(2, '0');
    const dd = String(parsed.getDate()).padStart(2, '0');
    const hh = String(parsed.getHours()).padStart(2, '0');
    const min = String(parsed.getMinutes()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd} ${hh}:${min}`;
}
