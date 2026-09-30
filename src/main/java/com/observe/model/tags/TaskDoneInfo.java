package com.observe.model.tags;

import com.observe.model.Record;

/**
 * Compilation summary: {@code <task_done success='..' nmsize='..' count='..' stamp='..'/>}.
 */
public class TaskDoneInfo extends Record {
    public Boolean success;
    public int nmsize;
    public long count;
    public long stamp = -1;
    public int inlinedBytes;

    @Override
    public String toString() {
        return String.format("    TASK_DONE success=%s nmsize=%d count=%d stamp=%d inlined_bytes=%d",
            success, nmsize, count, stamp, inlinedBytes);
    }
}
