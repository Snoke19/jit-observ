import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {attributeValueRole, xmlSyntaxClass, type XmlSyntaxRole,} from '@/lib/colors/xml-syntax-colors.ts';

const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf8');

function block(selector: string): string {
    const start = css.indexOf(`${selector} {`);
    if (start < 0) throw new Error(`CSS block ${selector} not found`);
    return css.slice(start, css.indexOf('\n}', start));
}

const EXPECTED_CLASSES: Record<XmlSyntaxRole, string> = {
    tagName: 'text-sig-type',
    attributeName: 'text-xml-attribute',
    string: 'text-xml-string',
    number: 'text-xml-number',
    boolean: 'text-xml-boolean',
    punctuation: 'text-sig-punctuation',
};

describe('xmlSyntaxClass', () => {
    it('maps every semantically named XML syntax role', () => {
        for (const role of Object.keys(EXPECTED_CLASSES) as XmlSyntaxRole[]) {
            expect(xmlSyntaxClass(role), role).toBe(EXPECTED_CLASSES[role]);
        }
    });
});

describe('attributeValueRole', () => {
    it.each(['0', '1', '1139', '+7', '-7', '0.155', '.5', '5.', '-1.5e+3', '1E9', '+2.5e-4'])(
        'classifies %s as a number',
        (value) => expect(attributeValueRole(value)).toBe('number'),
    );

    it.each(['true', 'false'])('classifies %s as a boolean', (value) => {
        expect(attributeValueRole(value)).toBe('boolean');
    });

    it.each(['', 'True', 'FALSE', ' true', 'NaN', 'Infinity', '0x1', '1_000', '1.2.3', 'java.lang.Object', 'yes', 'null', '-'])(
        'classifies %j as a string',
        (value) => expect(attributeValueRole(value)).toBe('string'),
    );
});

describe('xml syntax tokens', () => {
    it('defines light and dark theme values and exposes them to Tailwind', () => {
        const theme = block('@theme inline');
        for (const token of ['attribute', 'string', 'number', 'boolean']) {
            expect(block(':root')).toContain(`--xml-${token}:`);
            expect(block('.dark')).toContain(`--xml-${token}:`);
            expect(theme).toContain(`--color-xml-${token}: var(--xml-${token});`);
        }
    });
});
