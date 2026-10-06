package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

public class EventEntry implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public long stamp;
    public String type;
    public String member;
}
