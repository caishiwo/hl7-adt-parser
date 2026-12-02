package com.caishiwo.hl7.model;

import java.time.LocalDateTime;

/**
 * 消息头（MSH 段）。
 *
 * @param messageType  消息类型，如 ADT
 * @param triggerEvent 触发事件，A01=住院登记 A02=转科 A03=出院 A04=门诊登记 A08=信息更新
 */
public record MessageHeader(
        String sendingApplication,
        String sendingFacility,
        LocalDateTime timestamp,
        String messageType,
        String triggerEvent,
        String controlId,
        String version
) {
    /** 是否是 ADT 类消息 */
    public boolean isAdt() {
        return messageType != null && "ADT".equalsIgnoreCase(messageType);
    }

    /** 是否为住院相关事件（A01/A02/A03） */
    public boolean isInpatientEvent() {
        return triggerEvent != null
                && ("A01".equals(triggerEvent) || "A02".equals(triggerEvent) || "A03".equals(triggerEvent));
    }
}
