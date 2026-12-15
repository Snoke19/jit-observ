const ESCAPE_MAP: Record<string, string> = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;',
};

const ESCAPE_PATTERN = /[&<>"']/g;

function escape(value: string): string {
    return value.replace(ESCAPE_PATTERN, char => ESCAPE_MAP[char]);
}

const SAFE_HTML_BRAND = Symbol('SafeHtml');

export interface SafeHtml {
    readonly value: string;
    readonly [SAFE_HTML_BRAND]: true;
}

function createSafeHtml(value: string): SafeHtml {
    const safeHtml: SafeHtml = {
        value,
        [SAFE_HTML_BRAND]: true,
    };
    return Object.freeze(safeHtml);
}

const EMPTY_HTML: SafeHtml = createSafeHtml('');

export function raw(value: string): SafeHtml {
    return value === '' ? EMPTY_HTML : createSafeHtml(value);
}

function isSafeHtml(value: unknown): value is SafeHtml {
    return typeof value === 'object' && value !== null && SAFE_HTML_BRAND in value;
}

type Interpolated = string | number | boolean | SafeHtml | null | undefined | readonly Interpolated[];

function appendStringified(parts: string[], value: Interpolated): void {
    if (value === null || value === undefined || value === false) return;
    if (isSafeHtml(value)) {
        parts.push(value.value);
    } else if (Array.isArray(value)) {
        for (const item of value) appendStringified(parts, item);
    } else {
        parts.push(escape(String(value)));
    }
}

export function html(strings: TemplateStringsArray, ...values: Interpolated[]): SafeHtml {
    const parts: string[] = [strings[0] ?? ''];
    for (let i = 0; i < values.length; i++) {
        appendStringified(parts, values[i]);
        parts.push(strings[i + 1] ?? '');
    }
    return createSafeHtml(parts.join(''));
}