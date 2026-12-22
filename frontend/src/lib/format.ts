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

const millisFormatter = new Intl.NumberFormat('en-US', {maximumFractionDigits: 3});

/**
 * Log-relative timestamps and durations in milliseconds (JVM uptime ms from
 * the HotSpot log). Comma thousands separator, period decimal separator,
 * up to 3 fractional digits to preserve fractional-millisecond precision.
 * These are not wall-clock instants, so they never go through Date.
 * Examples: 12 → "12 ms", 1250 → "1,250 ms", 1250.5 → "1,250.5 ms",
 * 0.125 → "0.125 ms".
 */
export function formatMillis(value: number | null): string {
    if (value === null) return 'N/A';
    return `${millisFormatter.format(value)} ms`;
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

/**
 * The method fields declaration formatting needs. `CompiledMethodInfo`
 * (method details) and the timeline `CompilationTimelineMethodRef` both
 * satisfy this shape; `modifiers` and the `constructor` flag exist only on
 * the former, so they are optional — a timeline ref identifies constructors
 * by their `<init>` name instead. The flag is spelled `isConstructor` because
 * every object already inherits a `constructor` property from `Object`:
 * naming the field `constructor` would make plain object literals fail the
 * type check.
 */
export type MethodDeclaration = {
    methodName?: string | null;
    signature?: string | null;
    returnTypeName?: string | null;
    paramTypeNames?: readonly string[] | null;
    modifiers?: string | null;
    isConstructor?: boolean;
};

export type MethodDeclarationParts = {
    isConstructor: boolean;
    returnTypeName: string | null;
    methodName: string | null;
    signature: string | null;
    paramTypeNames: readonly string[] | null;
};

/** Normalized optional fields shared by the text and HTML declaration renderers. */
export function methodDeclarationParts(method: MethodDeclaration): MethodDeclarationParts {
    const isConstructor = method.isConstructor === true || isConstructorName(method.methodName);
    return {
        isConstructor,
        returnTypeName: isConstructor ? null : method.returnTypeName?.trim() || null,
        methodName: method.methodName?.trim() || null,
        signature: method.signature?.trim() || null,
        paramTypeNames: method.paramTypeNames == null ? null : method.paramTypeNames,
    };
}

export type FormatDeclarationOptions = {
    /** Prefix the declaring class (`signature`), as timeline tooltip titles do. */
    qualifyWithSignature?: boolean;
};

/**
 * JITWatch names constructors `<init>`. This is the only signal the timeline
 * refs and the methods list have — the server's `constructor` flag exists only
 * on the method detail payload.
 */
export function isConstructorName(name: string | null | undefined): boolean {
    return name?.trim() === '<init>';
}

/**
 * One-line method declaration: `[modifiers] [returnType] [signature.]name(params)`.
 *
 * Constructors have no return type — detected via the `isConstructor` flag or
 * the `<init>` name timeline refs carry. A `null` parameter list means the
 * parameters are unknown (not "no arguments"), so the parentheses are omitted
 * rather than inventing `name()`; a known-empty list renders `name()`. The
 * declaring class qualifies the member only when qualifying is requested and
 * there is a member name (or nothing else identifies the member, in which
 * case the bare signature is the declaration).
 */
export function formatDeclaration(method: MethodDeclaration, options: FormatDeclarationOptions = {}): string {
    const {returnTypeName, methodName, signature: className, paramTypeNames} = methodDeclarationParts(method);
    const parameters = paramTypeNames === null ? null : `(${paramTypeNames.join(', ')})`;
    const member = methodName ? `${methodName}${parameters ?? ''}` : parameters ?? '';
    const qualified = member
        ? (options.qualifyWithSignature && className && (methodName || !returnTypeName) ? `${className}.${member}` : member)
        : (options.qualifyWithSignature ? className : null);

    return [method.modifiers?.trim(), returnTypeName, qualified].filter(Boolean).join(' ');
}