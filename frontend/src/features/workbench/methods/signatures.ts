export function shortTypeName(typeName: string): string {
    const genericStart = typeName.indexOf('<');
    if (genericStart >= 0) {
        const raw = typeName.slice(0, genericStart);
        const tail = typeName.slice(genericStart);
        return `${shortTypeName(raw)}${tail}`;
    }

    const lastDot = typeName.lastIndexOf('.');
    return lastDot >= 0 ? typeName.slice(lastDot + 1) : typeName;
}
