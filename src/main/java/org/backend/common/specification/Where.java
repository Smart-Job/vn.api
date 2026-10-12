package org.backend.common.specification;

import lombok.Getter;

@Getter
public class Where {
    private final String property;
    private final Operator operator;
    private final Object value;

    public Where(String property, Object value) {
        this(property, Operator.EQUAL, value);
    }

    public Where(String property, Operator operator, Object value) {
        this.property = property;
        this.operator = operator;
        this.value = value;
    }
}
