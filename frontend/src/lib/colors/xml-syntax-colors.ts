import {methodSignatureClass} from '@/lib/colors/method-signature-colors.ts';

/**
 * Central styling for XML attributes and values rendered in the compilation
 * tag tree. A separate semantic dimension from method-signature and
 * classification colors: tag names and punctuation reuse the existing
 * `--sig-type`/`--sig-punctuation` roles, while attribute names, strings,
 * numbers and booleans use the dedicated `--xml-*` tokens in `src/index.css`.
 */
export type XmlSyntaxRole =
    | 'tagName'
    | 'attributeName'
    | 'string'
    | 'number'
    | 'boolean'
    | 'punctuation';

const XML_SYNTAX_CLASSES: Record<XmlSyntaxRole, string> = {
    tagName: methodSignatureClass('type'),
    attributeName: 'text-xml-attribute',
    string: 'text-xml-string',
    number: 'text-xml-number',
    boolean: 'text-xml-boolean',
    punctuation: methodSignatureClass('punctuation'),
};

export function xmlSyntaxClass(role: XmlSyntaxRole): string {
    return XML_SYNTAX_CLASSES[role];
}

export type XmlAttributeValueRole = 'string' | 'number' | 'boolean';

const NUMERIC_VALUE = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/;

export function attributeValueRole(value: string): XmlAttributeValueRole {
    if (NUMERIC_VALUE.test(value)) return 'number';
    if (value === 'true' || value === 'false') return 'boolean';
    return 'string';
}
