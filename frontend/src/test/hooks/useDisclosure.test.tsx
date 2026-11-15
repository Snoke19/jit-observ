import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useDisclosure} from '@/hooks/useDisclosure.ts';

describe('useDisclosure', () => {
    it('is closed by default', () => {
        const {result} = renderHook(() => useDisclosure());

        expect(result.current.isOpen).toBe(false);
    });

    it('opens and closes', () => {
        const {result} = renderHook(() => useDisclosure());

        act(() => result.current.open());
        expect(result.current.isOpen).toBe(true);

        act(() => result.current.close());
        expect(result.current.isOpen).toBe(false);
    });

    it('supports setOpen for onOpenChange callbacks', () => {
        const {result} = renderHook(() => useDisclosure());

        act(() => result.current.setOpen(true));
        expect(result.current.isOpen).toBe(true);

        act(() => result.current.setOpen(false));
        expect(result.current.isOpen).toBe(false);
    });
});
