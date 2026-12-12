package com.observe.domain.session.mapper;

import java.util.UUID;

public interface UuidMapping {

    default String uuidToString(UUID value) {
        return value == null ? null : value.toString();
    }
}