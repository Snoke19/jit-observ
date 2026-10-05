package com.observe.model.tags;

import com.observe.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.util.Attrs.shortName;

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
