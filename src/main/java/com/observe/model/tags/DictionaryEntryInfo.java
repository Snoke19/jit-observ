package com.observe.model.tags;

import com.observe.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class DictionaryEntryInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * type | klass | method
     */
    public String category;
    public String id;
    public String name;
    public String description;

    @Override
    public String toString() {
        return String.format("    %-6s #%-6s %s", category, id, description);
    }
}
