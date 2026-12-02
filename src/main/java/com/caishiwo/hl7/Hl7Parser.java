package com.caishiwo.hl7;

import com.caishiwo.hl7.model.AdtMessage;
import com.caishiwo.hl7.model.MessageHeader;
import com.caishiwo.hl7.model.Patient;
import com.caishiwo.hl7.model.Visit;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * HL7 v2.x ADT 消息解析器。
 *
 * 设计取向：**能解析就不报错，解析不了才抛异常**。
 * 医院里的消息经常缺字段、日期不规范、长度超限，
 * 因为这些原因让整条消息解析失败，等于把"不完美"升级成"不可用"。
 * 所以：必需的段缺失 → 抛异常；可选字段有问题 → 记 warning 并继续。
 */
public class Hl7Parser {

    private static final DateTimeFormatter DATE_TIME_14 = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter DATE_TIME_12 = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DateTimeFormatter DATE_8 = DateTimeFormatter.BASIC_ISO_DATE;

    public AdtMessage parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new Hl7ParseException("消息为空");
        }

        List<Segment> segments = splitSegments(raw);
        if (segments.isEmpty()) {
            throw new Hl7ParseException("消息里没有任何段");
        }

        Segment msh = segments.stream()
                .filter(Segment::isHeader)
                .findFirst()
                .orElseThrow(() -> new Hl7ParseException("缺少 MSH 段，不是合法的 HL7 消息"));

        if (!msh.id().equals(segments.get(0).id())) {
            throw new Hl7ParseException("MSH 必须是第一个段");
        }

        Hl7Escapes escapes = Hl7Escapes.fromEncodingChars(msh.field(2));
        List<String> warnings = new ArrayList<>();

        MessageHeader header = parseHeader(msh, escapes, warnings);

        Segment pid = firstOf(segments, "PID");
        Segment pv1 = firstOf(segments, "PV1");
        if (pid == null) {
            warnings.add("缺少 PID 段：患者信息为空");
        }
        if (pv1 == null) {
            warnings.add("缺少 PV1 段：就诊信息为空");
        }

        Patient patient = (pid == null) ? null : parsePatient(pid, escapes, warnings);
        Visit visit = (pv1 == null) ? null : parseVisit(pv1, escapes, warnings);

        return new AdtMessage(header, patient, visit, warnings);
    }

    // ---------- 分段 ----------

    /**
     * 按段切分。HL7 规定段分隔符是回车 \r，
     * 但实际文件里常见 \r\n（Windows 导出）和 \n（手工编辑），三种都要认。
     */
    List<Segment> splitSegments(String raw) {
        String normalized = raw.replace("\r\n", "\r").replace('\n', '\r');
        List<Segment> segments = new ArrayList<>();
        for (String line : normalized.split("\r")) {
            if (!line.isBlank()) {
                segments.add(Segment.parse(line));
            }
        }
        return segments;
    }

    private Segment firstOf(List<Segment> segments, String id) {
        return segments.stream().filter(s -> id.equals(s.id())).findFirst().orElse(null);
    }

    // ---------- MSH ----------

    private MessageHeader parseHeader(Segment msh, Hl7Escapes escapes, List<String> warnings) {
        if (msh.field(9) == null) {
            warnings.add("MSH-9 缺失：无法确定消息类型与触发事件");
        }
        String messageType = text(msh.component(9, 1), escapes);
        String triggerEvent = text(msh.component(9, 2), escapes);

        if (messageType != null && !"ADT".equalsIgnoreCase(messageType)) {
            warnings.add("消息类型为 " + messageType + "，不是 ADT，本解析器的字段映射可能不适用");
        }

        return new MessageHeader(
                text(msh.field(3), escapes),
                text(msh.field(4), escapes),
                dateTime(msh.field(7), "MSH", 7, warnings),
                messageType,
                triggerEvent,
                text(msh.field(10), escapes),
                text(msh.field(12), escapes)
        );
    }

    // ---------- PID ----------

    private Patient parsePatient(Segment pid, Hl7Escapes escapes, List<String> warnings) {
        String patientId = text(pid.component(3, 1), escapes);
        if (patientId == null) {
            warnings.add("PID-3 缺失：患者标识为空，无法与其他系统对接");
        }

        LocalDate birthDate = null;
        String birth = pid.field(7);
        if (birth != null) {
            String trimmed = birth.length() > 8 ? birth.substring(0, 8) : birth;
            try {
                birthDate = LocalDate.parse(trimmed, DATE_8);
            } catch (DateTimeParseException e) {
                warnings.add("PID-7 出生日期格式无法识别：" + birth);
            }
        }

        return new Patient(
                patientId,
                text(pid.component(5, 1), escapes),
                text(pid.component(5, 2), escapes),
                birthDate,
                text(pid.field(8), escapes),
                text(pid.component(11, 1), escapes),
                text(pid.field(13), escapes)
        );
    }

    // ---------- PV1 ----------

    private Visit parseVisit(Segment pv1, Hl7Escapes escapes, List<String> warnings) {
        String doctorId = text(pv1.component(7, 1), escapes);
        String doctorFamily = text(pv1.component(7, 2), escapes);
        String doctorGiven = text(pv1.component(7, 3), escapes);
        String doctorName = (doctorFamily == null && doctorGiven == null)
                ? null
                : nullToEmpty(doctorFamily) + nullToEmpty(doctorGiven);

        String visitNumber = text(pv1.field(19), escapes);
        if (visitNumber == null) {
            warnings.add("PV1-19 缺失：就诊流水号为空，无法定位到具体这次就诊");
        }

        return new Visit(
                text(pv1.field(2), escapes),
                text(pv1.component(3, 1), escapes),
                text(pv1.component(3, 3), escapes),
                doctorId,
                doctorName,
                visitNumber
        );
    }

    // ---------- 工具 ----------

    private String text(String value, Hl7Escapes escapes) {
        if (value == null) {
            return null;
        }
        String decoded = escapes.decode(value).trim();
        return decoded.isEmpty() ? null : decoded;
    }

    private LocalDateTime dateTime(String value, String segmentId, int fieldNumber, List<String> warnings) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        try {
            if (v.length() >= 14) {
                return LocalDateTime.parse(v.substring(0, 14), DATE_TIME_14);
            }
            if (v.length() >= 12) {
                return LocalDateTime.parse(v.substring(0, 12), DATE_TIME_12);
            }
            if (v.length() >= 8) {
                return LocalDate.parse(v.substring(0, 8), DATE_8).atStartOfDay();
            }
        } catch (DateTimeParseException e) {
            warnings.add(segmentId + "-" + fieldNumber + " 时间格式无法识别：" + value);
            return null;
        }
        warnings.add(segmentId + "-" + fieldNumber + " 时间长度不足：" + value);
        return null;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 把多行消息按段拆开，方便命令行演示 */
    public static List<String> preview(String raw) {
        return Arrays.stream(raw.replace("\r\n", "\r").replace('\n', '\r').split("\r"))
                .filter(s -> !s.isBlank())
                .toList();
    }
}
