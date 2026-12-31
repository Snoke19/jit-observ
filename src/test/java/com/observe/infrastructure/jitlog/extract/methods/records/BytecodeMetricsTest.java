package com.observe.infrastructure.jitlog.extract.methods.records;

import com.chrisnewland.jitwatch.model.bytecode.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BytecodeMetricsTest {

    private static MemberBytecode emptyBytecode() {
        return new MemberBytecode(null, null);
    }

    private static LineTableEntry lineEntry(int bytecodeOffset, int sourceOffset) {
        LineTableEntry entry = mock(LineTableEntry.class);
        when(entry.getBytecodeOffset()).thenReturn(bytecodeOffset);
        when(entry.getSourceOffset()).thenReturn(sourceOffset);
        return entry;
    }

    private static BytecodeInstruction instruction(int offset) {
        BytecodeInstruction instr = mock(BytecodeInstruction.class);
        when(instr.getOffset()).thenReturn(offset);
        return instr;
    }

    @Test
    @DisplayName("from(null) returns the shared NONE instance")
    void from_null_returns_none() {
        assertThat(BytecodeMetrics.from(null)).isSameAs(BytecodeMetrics.none());
    }

    @Test
    @DisplayName("records with identical fields are equal and share hashCode")
    void record_equality() {
        BytecodeMetrics a = new BytecodeMetrics(1, 2, 3, 4, 5, 6);
        BytecodeMetrics b = new BytecodeMetrics(1, 2, 3, 4, 5, 6);
        BytecodeMetrics c = new BytecodeMetrics(1, 2, 3, 4, 5, 7);

        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
        assertThat(a).isNotEqualTo(c);
    }

    @Test
    @DisplayName("from(bytecode) is deterministic")
    void from_is_deterministic() {
        MemberBytecode bc = emptyBytecode();
        bc.setInstructions(List.of(instruction(5)));
        bc.addLineTableEntry(lineEntry(0, 10));

        assertThat(BytecodeMetrics.from(bc))
            .isEqualTo(BytecodeMetrics.from(bc));
    }

    @Test
    @DisplayName("fresh MemberBytecode: all three sub-objects are non-null (branches unreachable via public API)")
    void fresh_member_bytecode_never_hits_null_branches() {
        MemberBytecode bc = new MemberBytecode(null, null);

        assertThat(bc.getInstructions()).isNotNull();
        assertThat(bc.getExceptionTable()).isNotNull();
        assertThat(bc.getLineTable()).isNotNull();
    }

    @Nested
    @DisplayName("none()")
    class NoneTests {

        @Test
        void returns_shared_singleton() {
            assertThat(BytecodeMetrics.none()).isSameAs(BytecodeMetrics.none());
        }

        @Test
        void all_fields_are_null() {
            BytecodeMetrics none = BytecodeMetrics.none();

            assertThat(none.sizeBytes()).isNull();
            assertThat(none.instructionCount()).isNull();
            assertThat(none.exceptionHandlerCount()).isNull();
            assertThat(none.lineTableEntryCount()).isNull();
            assertThat(none.firstSourceLine()).isNull();
            assertThat(none.lastSourceLine()).isNull();
        }
    }

    @Nested
    @DisplayName("from(empty MemberBytecode)")
    class FromEmptyTests {

        @Test
        void all_counts_are_zero_and_line_fields_are_null() {
            BytecodeMetrics m = BytecodeMetrics.from(emptyBytecode());

            assertThat(m.sizeBytes()).isEqualTo(0);
            assertThat(m.instructionCount()).isEqualTo(0);
            assertThat(m.exceptionHandlerCount()).isEqualTo(0);
            assertThat(m.lineTableEntryCount()).isEqualTo(0);
            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
        }
    }

    @Nested
    @DisplayName("from(populated MemberBytecode)")
    class FromPopulatedTests {

        @Test
        void full_population() {
            MemberBytecode bc = emptyBytecode();

            bc.setInstructions(List.of(
                instruction(0),
                instruction(10),
                instruction(20)
            ));

            bc.addExceptionTableEntry(mock(ExceptionTableEntry.class));
            bc.addExceptionTableEntry(mock(ExceptionTableEntry.class));

            bc.addLineTableEntry(lineEntry(0, 10));
            bc.addLineTableEntry(lineEntry(5, 30));
            bc.addLineTableEntry(lineEntry(8, 5));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(21);
            assertThat(m.instructionCount()).isEqualTo(3);
            assertThat(m.exceptionHandlerCount()).isEqualTo(2);
            assertThat(m.lineTableEntryCount()).isEqualTo(3);
            assertThat(m.firstSourceLine()).isEqualTo(5);
            assertThat(m.lastSourceLine()).isEqualTo(30);
        }

        @Test
        void instructions_set_to_empty_list_leaves_size_at_zero() {
            MemberBytecode bc = emptyBytecode();
            bc.setInstructions(List.of());

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(0);
            assertThat(m.instructionCount()).isEqualTo(0);
        }

        @Test
        void single_instruction_size_is_offset_plus_one() {
            MemberBytecode bc = emptyBytecode();
            bc.setInstructions(List.of(instruction(15)));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(16);
            assertThat(m.instructionCount()).isEqualTo(1);
        }

        @Test
        void instruction_at_offset_zero_yields_size_one() {
            MemberBytecode bc = emptyBytecode();
            bc.setInstructions(List.of(instruction(0)));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(1);
            assertThat(m.instructionCount()).isEqualTo(1);
        }

        @Test
        void null_last_instruction_leaves_size_at_zero() {
            MemberBytecode bc = emptyBytecode();
            bc.setInstructions(Arrays.asList(instruction(10), null));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(0);
            assertThat(m.instructionCount()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("source range validation")
    class SourceRangeTests {

        @Test
        void single_positive_entry_produces_equal_first_and_last() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, 7));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isEqualTo(7);
            assertThat(m.lastSourceLine()).isEqualTo(7);
            assertThat(m.lineTableEntryCount()).isEqualTo(1);
        }

        @Test
        void multiple_entries_use_min_and_max_source_offsets() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, 10));
            bc.addLineTableEntry(lineEntry(4, 3));
            bc.addLineTableEntry(lineEntry(9, 55));
            bc.addLineTableEntry(lineEntry(12, 27));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isEqualTo(3);
            assertThat(m.lastSourceLine()).isEqualTo(55);
        }

        @Test
        void zero_source_offset_disqualifies_range_but_entry_count_still_reported() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, 0));
            bc.addLineTableEntry(lineEntry(4, 20));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
            assertThat(m.lineTableEntryCount()).isEqualTo(2);
        }

        @Test
        void single_zero_offset_entry_disqualifies_range() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, 0));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
            assertThat(m.lineTableEntryCount()).isEqualTo(1);
        }

        @Test
        void negative_source_offset_disqualifies_range() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, -1));
            bc.addLineTableEntry(lineEntry(4, 20));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
            assertThat(m.lineTableEntryCount()).isEqualTo(2);
        }

        @Test
        void last_source_offset_of_zero_still_disqualifies_range() {
            MemberBytecode bc = emptyBytecode();
            bc.addLineTableEntry(lineEntry(0, 10));
            bc.addLineTableEntry(lineEntry(4, 0));

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
        }
    }

    @Nested
    @DisplayName("null sub-objects on MemberBytecode")
    class NullSubObjects {

        @Test
        @DisplayName("getInstructions() == null → instructionCount is null, other fields survive")
        void null_instructions() {
            MemberBytecode bc = mock(MemberBytecode.class);
            when(bc.getInstructions()).thenReturn(null);
            when(bc.getExceptionTable()).thenReturn(mock(ExceptionTable.class));
            when(bc.getLineTable()).thenReturn(mock(LineTable.class));
            when(bc.size()).thenReturn(10);

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.instructionCount()).isNull();
            assertThat(m.sizeBytes()).isEqualTo(10);
            assertThat(m.exceptionHandlerCount()).isNotNull();
            assertThat(m.lineTableEntryCount()).isNotNull();
        }

        @Test
        @DisplayName("getExceptionTable() == null → exceptionHandlerCount is null")
        void null_exception_table() {
            MemberBytecode bc = mock(MemberBytecode.class);
            when(bc.getInstructions()).thenReturn(List.of());
            when(bc.getExceptionTable()).thenReturn(null);
            when(bc.getLineTable()).thenReturn(mock(LineTable.class));
            when(bc.size()).thenReturn(10);

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.exceptionHandlerCount()).isNull();
            assertThat(m.instructionCount()).isEqualTo(0);
            assertThat(m.sizeBytes()).isEqualTo(10);
        }

        @Test
        @DisplayName("getLineTable() == null → all three line-derived fields are null")
        void null_line_table() {
            MemberBytecode bc = mock(MemberBytecode.class);
            when(bc.getInstructions()).thenReturn(List.of());
            when(bc.getExceptionTable()).thenReturn(mock(ExceptionTable.class));
            when(bc.getLineTable()).thenReturn(null);
            when(bc.size()).thenReturn(10);

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.lineTableEntryCount()).isNull();
            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
            assertThat(m.sizeBytes()).isEqualTo(10);
            assertThat(m.instructionCount()).isEqualTo(0);
        }

        @Test
        @DisplayName("all sub-objects null → all six fields null except size")
        void all_sub_objects_null() {
            MemberBytecode bc = mock(MemberBytecode.class);
            when(bc.getInstructions()).thenReturn(null);
            when(bc.getExceptionTable()).thenReturn(null);
            when(bc.getLineTable()).thenReturn(null);
            when(bc.size()).thenReturn(10);

            BytecodeMetrics m = BytecodeMetrics.from(bc);

            assertThat(m.sizeBytes()).isEqualTo(10);
            assertThat(m.instructionCount()).isNull();
            assertThat(m.exceptionHandlerCount()).isNull();
            assertThat(m.lineTableEntryCount()).isNull();
            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
        }
    }

    @Nested
    @DisplayName("hasSourceRange (via mocked LineTable)")
    class HasSourceRangeTests {

        static Stream<int[]> invalidRanges() {
            return Stream.of(
                null,       // null → range != null fails
                new int[]{},        // length 0 < 2
                new int[]{5},       // length 1 < 2
                new int[]{0, 10},   // range[0] > 0 fails
                new int[]{10, 0},   // range[1] > 0 fails
                new int[]{0, 0},    // both fail
                new int[]{-1, 10},  // range[0] > 0 fails
                new int[]{10, -1}   // range[1] > 0 fails
            );
        }

        static Stream<Arguments> validRanges() {
            return Stream.of(
                Arguments.of(new int[]{1, 1}, 1, 1),
                Arguments.of(new int[]{10, 20}, 10, 20),
                Arguments.of(new int[]{1, Integer.MAX_VALUE}, 1, Integer.MAX_VALUE),
                Arguments.of(new int[]{42, 42}, 42, 42)
            );
        }

        @ParameterizedTest(name = "range={0}")
        @MethodSource("invalidRanges")
        void invalid_ranges_yield_null_bounds(int[] range) {
            BytecodeMetrics m = fromSourceRange(range);

            assertThat(m.firstSourceLine()).isNull();
            assertThat(m.lastSourceLine()).isNull();
            assertThat(m.lineTableEntryCount()).isEqualTo(1);
        }

        @ParameterizedTest(name = "range=[{0},{1}] → {0}..{1}")
        @MethodSource("validRanges")
        void valid_ranges_yield_bounds(int[] range, int expectedFirst, int expectedLast) {
            BytecodeMetrics m = fromSourceRange(range);

            assertThat(m.firstSourceLine()).isEqualTo(expectedFirst);
            assertThat(m.lastSourceLine()).isEqualTo(expectedLast);
            assertThat(m.lineTableEntryCount()).isEqualTo(1);
        }

        private BytecodeMetrics fromSourceRange(int[] range) {
            MemberBytecode bc = mock(MemberBytecode.class);
            LineTable lineTable = mock(LineTable.class);
            when(bc.getInstructions()).thenReturn(List.of());
            when(bc.getExceptionTable()).thenReturn(mock(ExceptionTable.class));
            when(bc.getLineTable()).thenReturn(lineTable);
            when(lineTable.getSourceRange()).thenReturn(range);
            when(lineTable.size()).thenReturn(1);
            when(bc.size()).thenReturn(10);
            return BytecodeMetrics.from(bc);
        }
    }
}