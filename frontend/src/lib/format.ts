const LOCAL_TIMESTAMP_PATTERN = /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/;

const integerFormatter = new Intl.NumberFormat('en-US');

/** Integer counts with thousands separators ("1,912"). */
export function formatCount(value: number): string {
    return integerFormatter.format(value);
}

const BYTE_UNITS = ['B', 'KB', 'MB', 'GB'] as const;

/** Byte sizes in binary units; 1912 → "1,912 B", 616000 → "601.6 KB". */
export function formatBytes(bytes: number | null): string {
    if (bytes === null) return 'N/A';

    let value = bytes;
    let unit = 0;
    while (value >= 1024 && unit < BYTE_UNITS.length - 1) {
        value /= 1024;
        unit += 1;
    }

    const fractionDigits = unit === 0 ? 0 : value >= 100 ? 0 : 1;
    return `${value.toFixed(fractionDigits)} ${BYTE_UNITS[unit]}`;
}

/** Gradation boundaries in seconds; month/year are the averages (30.44 d / 365.25 d). */
const TIME_UNITS = [
    {limit: 60, divisor: 1, unit: 's'},
    {limit: 3_600, divisor: 60, unit: 'min'},
    {limit: 86_400, divisor: 3_600, unit: 'h'},
    {limit: 604_800, divisor: 86_400, unit: 'd'},
    {limit: 2_629_746, divisor: 604_800, unit: 'w'},
    {limit: 31_556_952, divisor: 2_629_746, unit: 'mo'},
    {limit: Number.POSITIVE_INFINITY, divisor: 31_556_952, unit: 'y'},
] as const;

const scaledTimeFormatter = new Intl.NumberFormat('en-US', {maximumSignificantDigits: 3});

/**
 * Log-relative timestamps (JVM uptime seconds from the HotSpot log) in a unit
 * matching the value's size: seconds keep millisecond resolution, larger
 * values gradate to min/h/d/w/mo/y with 3 significant digits
 * (1.985 s, 2.5 min, 3.43 h, 4.56 d, 2.1 w, 2.5 mo, 2 y). These are not
 * wall-clock instants, so they never go through Date.
 */
export function formatSeconds(value: number | null): string {
    if (value === null) return 'N/A';

    const {divisor, unit} = TIME_UNITS.find(({limit}) => value < limit)
    ?? TIME_UNITS[TIME_UNITS.length - 1];
    return unit === 's'
        ? formatLogSeconds(value)
        : `${scaledTimeFormatter.format(value / divisor)} ${unit}`;
}

/**
 * Log-relative timestamps (JVM uptime seconds from the HotSpot log) with
 * millisecond resolution: 1.985 → "1.985 s". These are not wall-clock
 * instants, so they never go through Date.
 */
export function formatLogSeconds(seconds: number): string {
    return `${Math.round(seconds * 1000) / 1000} s`;
}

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

    const yyyy = parsed.getFullYear();
    const mm = String(parsed.getMonth() + 1).padStart(2, '0');
    const dd = String(parsed.getDate()).padStart(2, '0');
    const hh = String(parsed.getHours()).padStart(2, '0');
    const min = String(parsed.getMinutes()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd} ${hh}:${min}`;
}

export function formatBaseTimestamp(value: number): string {
    if (value > 0) {
        const date = new Date(value);
        if (!Number.isNaN(date.getTime())) {
            return formatLocalTimestamp(date.toISOString());
        }
    }
    return '-';
}


const numberFormatter = new Intl.NumberFormat('en-US');

export function formatNumber(value: number): string {
    return numberFormatter.format(value);
}

export function formatPercent(value: number, total: number): string {
    if (total <= 0) return '0.00%';
    return `${((value / total) * 100).toFixed(2)}%`;
}