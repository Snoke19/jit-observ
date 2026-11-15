import type {CompiledMethod} from '@/lib/api/types.ts';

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

export function compactSignature(method: CompiledMethod): string {
    const params = (method.paramTypeNames ?? []).map(shortTypeName).join(', ');
    return `${method.memberName}(${params})`;
}
