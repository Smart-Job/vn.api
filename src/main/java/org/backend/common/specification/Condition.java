package org.backend.common.specification;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

@Getter
public class Condition {
    private final List<Where> whereList = new ArrayList<>();

    public Condition append(Where where) {
        whereList.add(where);
        return this;
    }
}
