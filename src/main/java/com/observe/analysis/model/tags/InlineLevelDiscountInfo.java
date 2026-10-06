package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class InlineLevelDiscountInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public int level = -1;
    public String callee;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    LEVEL_DISCOUNT %s level=%d", shortName(callee), level);
    }
}
