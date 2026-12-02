package com.caishiwo.hl7;

/**
 * 解析失败时抛出，带出错位置。
 *
 * 为什么要带位置：HL7 消息是一行几百个字符的竖线分隔串，
 * 只说"解析失败"等于没说。必须告诉使用者是第几段、第几个字段出的问题。
 */
public class Hl7ParseException extends RuntimeException {

    private final String segmentId;
    private final Integer fieldNumber;

    public Hl7ParseException(String message) {
        super(message);
        this.segmentId = null;
        this.fieldNumber = null;
    }

    public Hl7ParseException(String message, String segmentId, Integer fieldNumber) {
        super(message + (segmentId == null ? "" : " [段 "
                + segmentId + (fieldNumber == null ? "" : ", 字段 " + fieldNumber) + "]"));
        this.segmentId = segmentId;
        this.fieldNumber = fieldNumber;
    }

    public String segmentId() {
        return segmentId;
    }

    public Integer fieldNumber() {
        return fieldNumber;
    }
}
