package com.observe.session.serialization;

import com.google.protobuf.DescriptorProtos;
import com.google.protobuf.Descriptors;
import com.observe.analysis.report.proto.ReportProto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the Protobuf storage contract (P0.20): field numbers, reserved ranges,
 * and nullability carriers. Any renumbering, reuse, or presence change fails
 * the build instead of silently corrupting persisted reports on user disks.
 */
@DisplayName("report.proto storage contract")
class ReportProtoContractTest {

    private static Descriptors.Descriptor message(String name) {
        Descriptors.Descriptor descriptor = ReportProto.getDescriptor().findMessageTypeByName(name);
        assertThat(descriptor).as("message %s exists", name).isNotNull();
        return descriptor;
    }

    private static void assertFieldNumbers(Descriptors.Descriptor descriptor, Map<Integer, String> expected) {
        assertThat(descriptor.getFields())
            .as("%s has exactly the frozen fields", descriptor.getName())
            .hasSize(expected.size());
        expected.forEach((number, name) -> {
            Descriptors.FieldDescriptor field = descriptor.findFieldByNumber(number);
            assertThat(field)
                .as("%s field %d is %s", descriptor.getName(), number, name)
                .isNotNull();
            assertThat(field.getName()).isEqualTo(name);
        });
    }

    private static void assertReserved(Descriptors.Descriptor descriptor, int first, int lastInclusive) {
        List<DescriptorProtos.DescriptorProto.ReservedRange> ranges =
            descriptor.toProto().getReservedRangeList();
        boolean covered = ranges.stream()
            .anyMatch(range -> range.getStart() <= first && range.getEnd() > lastInclusive);
        assertThat(covered)
            .as("%s reserves %d to %d", descriptor.getName(), first, lastInclusive)
            .isTrue();
    }

    @Test
    @DisplayName("Report keeps parser_info on field 1, format_version on field 10, and reserves 2 to 9")
    void test_report_fields_are_frozen() {
        Descriptors.Descriptor report = message("Report");

        assertFieldNumbers(report, Map.of(1, "parser_info", 10, "format_version"));
        assertReserved(report, 2, 9);
    }

    @Test
    @DisplayName("ParserInfo keeps fields 1 to 20 and reserves 21 to 29")
    void test_parser_info_fields_are_frozen() {
        Descriptors.Descriptor info = message("ParserInfo");

        assertFieldNumbers(info, Map.ofEntries(
            Map.entry(1, "log_file"),
            Map.entry(2, "vm_command"),
            Map.entry(3, "located_classes"),
            Map.entry(4, "model_parse_errors"),
            Map.entry(5, "has_parse_error"),
            Map.entry(6, "hidden_class_warning_needed"),
            Map.entry(7, "hidden_class_warning"),
            Map.entry(8, "assembly_available"),
            Map.entry(9, "disassembler_filename"),
            Map.entry(10, "disassembler_library_path"),
            Map.entry(11, "class_locations"),
            Map.entry(12, "parse_errors"),
            Map.entry(13, "log_messages"),
            Map.entry(14, "header_lines"),
            Map.entry(15, "class_loader_lines"),
            Map.entry(16, "compilation_lines"),
            Map.entry(17, "assembly_lines"),
            Map.entry(18, "header"),
            Map.entry(19, "jdk_major_version"),
            Map.entry(20, "base_timestamp")));
        assertReserved(info, 21, 29);
    }

    @Test
    @DisplayName("HeaderLine keeps fields 1 to 2 and reserves 3 to 9")
    void test_header_line_fields_are_frozen() {
        Descriptors.Descriptor header = message("HeaderLine");

        assertFieldNumbers(header, Map.of(1, "number", 2, "line"));
        assertReserved(header, 3, 9);
    }

    @Test
    @DisplayName("nullability carriers stay as declared (plain vs optional strings)")
    void test_string_presence_is_frozen() {
        Descriptors.Descriptor info = message("ParserInfo");

        assertThat(info.findFieldByNumber(1).hasPresence())
            .as("log_file stays a plain proto3 string (empty collapses to null)").isFalse();
        assertThat(info.findFieldByNumber(2).hasPresence())
            .as("vm_command stays a plain proto3 string (empty collapses to null)").isFalse();
        assertThat(info.findFieldByNumber(7).hasPresence())
            .as("hidden_class_warning stays optional (real null)").isTrue();
        assertThat(info.findFieldByNumber(9).hasPresence())
            .as("disassembler_filename stays optional (real null)").isTrue();
        assertThat(info.findFieldByNumber(10).hasPresence())
            .as("disassembler_library_path stays optional (real null)").isTrue();
    }
}
