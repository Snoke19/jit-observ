package com.observe.domain.jitlog.extract;

/**
 * One piece of a session's analysis, built from already-parsed, per-call
 * state. Implementations take whatever context they need via constructor and
 * are single-use: construct, call {@link #extract()} once, discard.
 */
public interface Extractor<T> {
    T extract();
}
