import type {CompiledMethod} from '@/lib/api';

/**
 * Compact, readable method signature: short class name, member name,
 * parameter types. Types keep only the part after the last package segment
 * so `com.observe.demo.DiscountStrategy[]` renders as `DiscountStrategy[]`.
 */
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

/** `Test.run(DiscountStrategy[], int[], long)` — secondary line under the table's name cell. */
export function compactSignature(method: CompiledMethod): string {
    const params = (method.paramTypeNames ?? []).map(shortTypeName).join(', ');
    return `${method.memberName}(${params})`;
}

/** Full declaring class with parameter types, e.g. `com.observe.demo.Test.run(...)`. */
export function fullSignature(method: CompiledMethod): string {
    const className = method.classSignature ?? '<unknown class>';
    const params = (method.paramTypeNames ?? []).join(', ');
    return `${className}.${method.memberName}(${params})`;
}

/** `returnType name(params)` used in the detail panel header. */
export function readableSignature(method: CompiledMethod): string {
    const params = (method.paramTypeNames ?? []).map(shortTypeName).join(', ');
    const name = method.constructor ? method.memberName : `${method.returnTypeName ?? 'void'} ${method.memberName}`;

    return `${name}(${params})`;
}
