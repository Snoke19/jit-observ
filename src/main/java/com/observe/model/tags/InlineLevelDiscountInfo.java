package com.observe.model.tags;

import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class InlineLevelDiscountInfo extends Record {
    public int level = -1;
    public String callee;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    LEVEL_DISCOUNT %s level=%d", shortName(callee), level);
    }
}
