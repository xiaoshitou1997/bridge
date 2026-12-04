package cn.bridge.common.web;

import java.util.List;

public record Page<T>(List<T> rows, long total) {

    public Page {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    public static <T> Page<T> empty() {
        return new Page<>(List.of(), 0);
    }
}
