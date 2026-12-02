package com.caishiwo.hl7;

import com.caishiwo.hl7.model.AdtMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 解析器测试。
 *
 * 每条用例对应一种真实会遇到的脏数据：段缺失、日期不规范、
 * 换行符不一致、姓名里含转义字符……医院对接现场全都是这种问题。
 *
 * 刻意只用 JUnit 原生断言：本项目的卖点之一是"零第三方运行时依赖"，
 * 测试也不该偷偷引入 AssertJ 这类库。
 */
class Hl7ParserTest {

    private final Hl7Parser parser = new Hl7Parser();

    private static final String A01 = String.join("\n",
            "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202103000||ADT^A01|MSG001|P|2.5",
            "EVN|A01|20261202103000",
            "PID|1||P000123^^^HOSP001^MR||张^三||19800115|M|||北京市朝阳区某路1号||13800138000",
            "PV1|1|I|WARD1^01^08||||DOC001^李^四|||MED|||||||||V20261202001");

    @Test
    @DisplayName("完整住院登记消息能解析出消息头、患者、就诊三部分")
    void shouldParseInpatientRegistration() {
        AdtMessage message = parser.parse(A01);

        assertEquals("ADT", message.header().messageType());
        assertEquals("A01", message.header().triggerEvent());
        assertEquals("MSG001", message.header().controlId());
        assertEquals("2.5", message.header().version());
        assertEquals(LocalDateTime.of(2026, 12, 2, 10, 30), message.header().timestamp());
        assertTrue(message.header().isInpatientEvent());

        assertEquals("P000123", message.patient().patientId());
        assertEquals("张三", message.patient().displayName());
        assertEquals("男", message.patient().genderText());
        assertEquals(LocalDate.of(1980, 1, 15), message.patient().birthDate());
        assertEquals("13800138000", message.patient().phone());

        assertEquals("住院", message.visit().patientClassText());
        assertEquals("WARD1", message.visit().ward());
        assertEquals("08", message.visit().bed());
        assertEquals("李四", message.visit().attendingDoctorName());
        assertEquals("V20261202001", message.visit().visitNumber());

        assertFalse(message.hasWarnings());
    }

    @Test
    @DisplayName("MSH 段字段偏移要正确：MSH-3 是发送应用，不是编码字符")
    void shouldHandleMshFieldOffset() {
        AdtMessage message = parser.parse(A01);

        // 若偏移写错，这里会拿到 ^~\& 或 RECEIVING
        assertEquals("HIS", message.header().sendingApplication());
        assertEquals("HOSP001", message.header().sendingFacility());
    }

    @Test
    @DisplayName("姓名里的 \\F\\ 转义要还原成竖线，而不是当成字段分隔")
    void shouldDecodeEscapeSequences() {
        String raw = String.join("\n",
                "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202091500||ADT^A04|MSG002|P|2.5",
                "PID|1||P000456^^^HOSP001^MR||王\\F\\五||19920305|F",
                "PV1|1|O|OPD^02^||||DOC002^赵^六|||||||||V20261202002");

        AdtMessage message = parser.parse(raw);

        assertEquals("王|五", message.patient().displayName());
    }

    @Test
    @DisplayName("缺 PV1 段时不全盘失败，而是给 warning、就诊信息为 null")
    void shouldWarnButNotFailWhenPv1Missing() {
        String raw = String.join("\n",
                "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202103000||ADT^A08|MSG003|P|2.5",
                "PID|1||P000789^^^HOSP001^MR||李^四||19750320|M");

        AdtMessage message = parser.parse(raw);

        assertNull(message.visit());
        assertEquals("李四", message.patient().displayName());
        assertTrue(message.warnings().stream().anyMatch(w -> w.contains("PV1")));
    }

    @Test
    @DisplayName("没有 MSH 段应直接抛异常，而不是返回半个对象")
    void shouldThrowWhenMshMissing() {
        Hl7ParseException e = assertThrows(Hl7ParseException.class,
                () -> parser.parse("PID|1||P000123||张^三"));
        assertTrue(e.getMessage().contains("MSH"));
    }

    @Test
    @DisplayName("MSH 不在第一段应抛异常（真实对接里出现过消息被截断的情况）")
    void shouldThrowWhenMshNotFirst() {
        String raw = String.join("\n",
                "PID|1||P000123^^^HOSP001^MR||张^三||19800115|M",
                "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202103000||ADT^A01|MSG004|P|2.5");

        Hl7ParseException e = assertThrows(Hl7ParseException.class, () -> parser.parse(raw));
        assertTrue(e.getMessage().contains("第一个段"));
    }

    @Test
    @DisplayName("出生日期非法时记 warning 并置空，不抛异常")
    void shouldWarnOnInvalidBirthDate() {
        String raw = String.join("\n",
                "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202103000||ADT^A04|MSG005|P|2.5",
                "PID|1||P000999^^^HOSP001^MR||周^七||19801315|F",
                "PV1|1|O|OPD^01^||||DOC003^吴^八|||||||||V20261202003");

        AdtMessage message = parser.parse(raw);

        assertNull(message.patient().birthDate());
        assertTrue(message.warnings().stream().anyMatch(w -> w.contains("出生日期")));
    }

    @Test
    @DisplayName("\\r、\\n、\\r\\n 三种段分隔都应支持（Windows 导出常是 \\r\\n）")
    void shouldHandleAllLineSeparators() {
        String crlf = A01.replace("\n", "\r\n");
        String cr = A01.replace("\n", "\r");

        assertEquals("P000123", parser.parse(crlf).patient().patientId());
        assertEquals("P000123", parser.parse(cr).patient().patientId());
    }

    @Test
    @DisplayName("空字段返回 null 而不是空字符串，便于区分「不存在」和「存在但为空」")
    void shouldReturnNullForEmptyField() {
        Segment pid = Segment.parse("PID|1||P000123||张^三");

        assertNull(pid.field(2));
        assertNull(pid.field(99));
        assertEquals("1", pid.field(1));
    }

    @Test
    @DisplayName("门诊登记 A04 也能解析，患者类型是「门诊」")
    void shouldParseOutpatientRegistration() {
        String raw = String.join("\n",
                "MSH|^~\\&|HIS|HOSP001|EMR|HOSP001|20261202091500||ADT^A04|MSG006|P|2.5",
                "PID|1||P000456^^^HOSP001^MR||王^五||19920305|F",
                "PV1|1|O|OPD^02^||||DOC002^赵^六|||||||||V20261202002");

        AdtMessage message = parser.parse(raw);

        assertEquals("A04", message.header().triggerEvent());
        assertFalse(message.header().isInpatientEvent());
        assertEquals("门诊", message.visit().patientClassText());
        assertEquals("OPD", message.visit().ward());
    }
}
