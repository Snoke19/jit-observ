export const SAFE_HTML_BRAND = Symbol('SafeHtml');

export interface SafeHtml {
    readonly value: string;
    readonly [SAFE_HTML_BRAND]: true;
}

const EMPTY_HTML: SafeHtml = Object.freeze({value: '', [SAFE_HTML_BRAND]: true as const});

export function raw(value: string): SafeHtml {
    return value === '' ? EMPTY_HTML : Object.freeze({value, [SAFE_HTML_BRAND]: true as const});
}

function isSafeHtml(value: unknown): value is SafeHtml {
    return typeof value === 'object' && value !== null && SAFE_HTML_BRAND in value;
}

const ESCAPE_MAP: Record<string, string> = {
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
};
const ESCAPE_PATTERN = /[&<>"']/g;

function escapeHtml(value: string): string {
    return value.replace(ESCAPE_PATTERN, char => ESCAPE_MAP[char]);
}

export type Child = string | number | boolean | null | undefined | SafeHtml | readonly Child[];

function stringify(value: Child): string {
    if (value === null || value === undefined || value === false) return '';
    if (isSafeHtml(value)) return value.value;
    if (Array.isArray(value)) return value.map(stringify).join('');
    return escapeHtml(String(value));
}

export function html(strings: TemplateStringsArray, ...values: Child[]): SafeHtml {
    let out = strings[0];
    for (let i = 0; i < values.length; i++) out += stringify(values[i]) + strings[i + 1];
    return raw(out);
}

export function attr(name: string, value: string | null | undefined | false): SafeHtml {
    return value ? raw(` ${name}="${escapeHtml(value)}"`) : EMPTY_HTML;
}