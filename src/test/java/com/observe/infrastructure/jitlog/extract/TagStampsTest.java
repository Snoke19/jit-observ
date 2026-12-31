package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class TagStampsTest {

    @Test
    void parses_stamps_with_fractional_precision_and_prefers_stamp_completed() {
        assertThat(TagStamps.stampMillis(tagWithStamp("1.732"))).isEqualTo(1732.0);
        assertThat(TagStamps.stampMillis(tagWithStamp("0.000125"))).isEqualTo(0.125);
        assertThat(TagStamps.stampMillis(new Tag("task_queued", "stamp='1.0' stamp_completed='1.5'", true))).isEqualTo(1500.0);
    }

    @Test
    void stamp_completed_takes_precedence_when_both_attributes_present() {
        Tag tag = new Tag("nmethod", "stamp='1.000' stamp_completed='2.500'", true);
        assertThat(TagStamps.stampMillis(tag)).isEqualTo(2500.0);
    }

    @Test
    void only_stamp_is_used_when_stamp_completed_absent() {
        Tag tag = new Tag("task_queued", "stamp='0.750'", true);
        assertThat(TagStamps.stampMillis(tag)).isEqualTo(750.0);
    }

    @Test
    void malformed_stamp_completed_does_not_fall_back_to_stamp() {
        Tag tag = new Tag("nmethod", "stamp='1.000' stamp_completed='not-a-number'", true);
        assertThat(TagStamps.stampMillis(tag)).isNull();
    }

    @Test
    void malformed_stamp_completed_with_valid_stamp_returns_null() {
        Tag tag = new Tag("nmethod", "stamp='5.000' stamp_completed=''", true);
        assertThat(TagStamps.stampMillis(tag)).isNull();
    }

    @Test
    void missing_both_attributes_returns_null() {
        Tag tag = new Tag("task", "compile_id='7'", true);
        assertThat(TagStamps.stampMillis(tag)).isNull();
    }

    @Test
    void malformed_numeric_value_returns_null() {
        assertThat(TagStamps.stampMillis(tagWithStamp("xyz"))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp("abc.def"))).isNull();
    }

    @Test
    void partially_parseable_value_is_rejected() {
        assertThat(TagStamps.stampMillis(tagWithStamp("1.25invalid"))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp("1.25abc"))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp("10.5ms"))).isNull();
    }

    @Test
    void fractional_milliseconds_are_preserved() {
        assertThat(TagStamps.stampMillis(tagWithStamp("0.000125"))).isEqualTo(0.125);
        assertThat(TagStamps.stampMillis(tagWithStamp("1.000500"))).isCloseTo(1000.5, org.assertj.core.data.Offset.offset(0.001));
        assertThat(TagStamps.stampMillis(tagWithStamp("10.123456"))).isCloseTo(10123.456, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void negative_timestamp_returns_null() {
        assertThat(TagStamps.stampMillis(tagWithStamp("-1.0"))).isNull();
    }

    @Test
    void non_finite_timestamp_returns_null() {
        assertThat(TagStamps.stampMillis(tagWithStamp("NaN"))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp("Infinity"))).isNull();
    }

    @Test
    void returns_null_for_missing_or_unparseable_stamps() {
        assertThat(TagStamps.stampMillis((Tag) null)).isNull();
        assertThat(TagStamps.stampMillis(new Tag("task", "", true))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp(""))).isNull();
        assertThat(TagStamps.stampMillis(tagWithStamp("xyz"))).isNull();
    }

    @Test
    void map_based_stampMillis_follows_same_semantics() {
        assertThat(TagStamps.stampMillis(Map.of("stamp", "1.0", "stamp_completed", "2.0"))).isEqualTo(2000.0);
        assertThat(TagStamps.stampMillis(Map.of("stamp", "1.0", "stamp_completed", "bad"))).isNull();
        assertThat(TagStamps.stampMillis(Map.of("stamp", "0.500"))).isEqualTo(500.0);
        assertThat(TagStamps.stampMillis(Map.of("compile_id", "7"))).isNull();
        assertThat(TagStamps.stampMillis((Map<String, String>) null)).isNull();
    }

    private static Tag tagWithStamp(String value) {
        return new Tag("task", "stamp='" + value + "'", true);
    }
}
