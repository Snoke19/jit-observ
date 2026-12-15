/**
 * Central styling for the parts of a Java method signature: which method, on
 * which declaring class, in which package, with which types.
 *
 * A signature is code syntax, not a classification, so its palette is a
 * restrained syntax-highlighting set (see the `--sig-*` tokens in
 * `src/index.css`) — distinct enough to read at a glance, never saturated
 * enough to compete with the compiler/level chips in the same row:
 *
 * - `method` — restrained blue-gray accent, semibold: the strongest
 *   element in the cell, without resembling a classification badge.
 * - `type` — subdued teal: return type and parameter types share one
 *   identical treatment.
 * - `class` — neutral gray, a step stronger than the package text: the
 *   declaring class is distinguished from types by hue and from the
 *   package by weight and contrast.
 * - `package` — muted: quiet context in front of the class name.
 * - `punctuation` — muted: parentheses, commas and the tree prefix.
 *
 * Signature text never carries compiler- or level-family classes — those
 * systems (see `src/lib/compiler-colors.ts` and `src/lib/level-colors.ts`)
 * classify compilations; this one styles code identity.
 */

export type MethodSignaturePart =
    | 'method'
    | 'type'
    | 'class'
    | 'package'
    | 'punctuation';

/**
 * Semantic role → CSS classes. Exhaustive over `MethodSignaturePart`; the
 * color utilities resolve to the `--sig-*` tokens in `src/index.css` and the
 * font weights carry the part of the hierarchy that contrast does not.
 */
const SIGNATURE_CLASSES: Record<MethodSignaturePart, string> = {
    method: 'text-sig-method font-semibold',
    type: 'text-sig-type',
    class: 'text-sig-class font-medium',
    package: 'text-sig-package',
    punctuation: 'text-sig-punctuation',
};

/** Classes for one signature part; exhaustive and type-safe over the roles. */
export function methodSignatureClass(part: MethodSignaturePart): string {
    return SIGNATURE_CLASSES[part];
}

export type ClassNameParts = { packageName: string; simpleName: string };

export function splitClassName(signature: string): ClassNameParts | null {
    const lastDot = signature.lastIndexOf('.');
    return lastDot >= 0
        ? {packageName: signature.slice(0, lastDot + 1), simpleName: signature.slice(lastDot + 1)}
        : null;
}