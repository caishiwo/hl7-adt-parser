package com.caishiwo.hl7.model;

import java.util.List;

/**
 * 一条解析完成的 ADT 消息。
 *
 * {@code warnings} 存在的意义：HL7 消息经常"能解析但不完整"——
 * 缺 PV1、日期格式不规范、字段超长。这些不该让整个解析失败
 * （医院线上系统不会因为一个字段缺失就停摆），但也不能悄悄吞掉。
 * 所以收集成 warnings，由调用方决定要不要告警。
 */
public record AdtMessage(
        MessageHeader header,
        Patient patient,
        Visit visit,
        List<String> warnings
) {

    public AdtMessage {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public boolean hasWarnings() {
        return !warnings.isEmpty();
    }
}
