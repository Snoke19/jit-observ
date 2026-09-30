package com.observe.model.tags;

import com.observe.model.Record;

public class BranchInfo extends Record {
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
