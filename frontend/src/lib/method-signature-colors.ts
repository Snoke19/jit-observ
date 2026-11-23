/**
 * Central styling for the parts of a Java method signature: which method, on
 * which declaring class, in which package, with which types.
 *
 * A signature is code syntax, not a classification, so the palette is
 * deliberately neutral (see the `--sig-*` tokens in `src/index.css`) and the
 * hierarchy comes from typography and restrained contrast instead of hue:
 *
 * - `method` — primary ink, semibold: the strongest element in the cell.
 * - `type` — secondary neutral ink: return type and parameter types share
 *   one identical treatment.
 * - `class` — secondary neutral ink, semibold at its smaller size: the
 *   declaring class is distinguished from types by weight, not color.
 * - `package` — muted: quiet context in front of the class name.
 * - `punctuation` — muted: parentheses, commas and the tree prefix.
 *
 * Signature text never carries compiler- or level-family colors — those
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
