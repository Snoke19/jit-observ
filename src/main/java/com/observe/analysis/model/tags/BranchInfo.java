package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class BranchInfo extends Record implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public int targetBci = -1;
    public long taken;
    public long notTaken;
    public double count;
    /**
     * "always", "never" or a number - kept as a String because the type varies.
     */
    public String prob;
    public Double probValue;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    BRANCH @%s -> %d taken=%d not_taken=%d prob=%s",
            bci, targetBci, taken, notTaken, prob);
    }
}
