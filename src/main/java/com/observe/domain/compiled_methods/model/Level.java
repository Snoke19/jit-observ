package com.observe.domain.compiled_methods.model;

import lombok.Getter;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Getter
public enum Level {
    LEVEL_0(0),
    LEVEL_1(1),
    LEVEL_2(2),
    LEVEL_3(3),
    LEVEL_4(4);

    private static final Map<Integer, Level> BY_VALUE = Arrays.stream(values())
        .collect(Collectors.toUnmodifiableMap(Level::getValue, Function.identity()));

    private final int value;

    Level(int value) {
        this.value = value;
    }

    public static Optional<Level> fromValue(Integer value) {
        return value == null ? Optional.empty() : Optional.ofNullable(BY_VALUE.get(value));
    }
}
