/**
 * Shared "data table" look built on top of the stock shadcn table primitives.
 * The header continues the toolbar's muted band, while rows are separated by
 * subtle zebra/hover tones instead of borders. Feature tables apply these
 * through `className` so every list in the app reads the same way.
 */

/** Applied to `<Table>`: header label typography + cell padding. */
export const dataTableClassName =
    '[&_th]:h-11 [&_th]:px-3 [&_th]:text-xs [&_th]:font-semibold [&_th]:uppercase ' +
    '[&_th]:tracking-wider [&_th]:text-muted-foreground [&_td]:px-3 [&_td]:py-2.5';

/** Applied to `<TableHeader>`: the same muted band as the integrated toolbar. */
export const dataTableHeaderClassName = 'bg-muted/50 [&_tr]:border-0';

/** Applied to `<TableBody>`: borderless rows with zebra striping and hover. */
export const dataTableBodyClassName =
    '[&_tr]:border-0 [&_tr:nth-child(even)]:bg-muted/35 [&_tr:hover]:bg-accent/60 ' +
    '[&_tr:nth-child(even):hover]:bg-accent/60';
