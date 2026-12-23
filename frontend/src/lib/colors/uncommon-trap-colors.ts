/**
 * Central styling for uncommon-trap visual elements.
 *
 * Uncommon traps are compilation-task diagnostic metadata describing uncommon
 * execution conditions that can trigger deoptimization. They are a normal JVM
 * mechanism, not errors or independent runtime timeline events, so they use
 * their own `--uncommon-trap` token (see `src/index.css`) — a muted coral-red
 * diagnostic accent rather than the success/warning/destructive status hues.
 *
 * The accent establishes visual identity for the trap card, header, index
 * badge and count badge. Attribute rows stay neutral: names are muted,
 * values are normal foreground in monospace, and the BCI chip is a neutral
 * outline — a bytecode position is not a classification.
 */

/** Card container: subtle semantic background and border accent. */
export const UNCOMMON_TRAP_CARD_CLASS = 'border-uncommon-trap/60 bg-uncommon-trap/6';

/** Hover state for the card border. */
export const UNCOMMON_TRAP_CARD_HOVER_CLASS = 'hover:border-uncommon-trap/70';

/** Header band: very subtle tinted background. */
export const UNCOMMON_TRAP_HEADER_CLASS = 'bg-uncommon-trap/6';

/** Index badge: semantic accent pill. */
export const UNCOMMON_TRAP_INDEX_CLASS = 'bg-uncommon-trap/12 text-uncommon-trap';

/** Count badge: consistent semantic badge. */
export const UNCOMMON_TRAP_COUNT_CLASS = 'bg-uncommon-trap/12 text-uncommon-trap';

/** BCI chip: neutral — a bytecode position, not a status. */
export const UNCOMMON_TRAP_BCI_CLASS =
    'border border-border bg-background text-muted-foreground';

/** Attribute name: muted foreground. */
export const UNCOMMON_TRAP_ATTR_NAME_CLASS = 'text-muted-foreground';

/** Attribute value: normal foreground, monospace. */
export const UNCOMMON_TRAP_ATTR_VALUE_CLASS = 'text-foreground font-mono';

/** Empty state: neutral muted styling. */
export const UNCOMMON_TRAP_EMPTY_CLASS = 'text-muted-foreground';
