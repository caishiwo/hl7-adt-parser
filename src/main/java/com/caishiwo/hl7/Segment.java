package com.caishiwo.hl7;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 一个 HL7 段，例如 {@code PID|1||P0001^^^HOSP^MR||张^三}。
 *
 * 这个类只做一件事：把竖线分隔的字符串切成可按下标访问的字段。
 * 它不理解任何业务含义——"PID-5 是姓名"这种知识属于 Hl7Parser。
 *
 * 【MSH 段的坑】HL7 规范里 MSH-1 就是字段分隔符本身，MSH-2 才是编码字符。
 * 所以按竖线切分后，数组下标和字段号的对应关系在 MSH 段里差一位：
 *   MSH|^~\&|APP|FAC|...
 *   切分后：["MSH", "^~\&", "APP", "FAC", ...]
 *   MSH-2 = 下标 1，MSH-3 = 下标 2 …… 即 MSH-n = 下标 (n-1)
 * 而普通段是 PID-1 = 下标 1，即 PID-n = 下标 n。
 * 这是 HL7 最容易写错的地方，几乎没有之一。
 */
public final class Segment {

    public static final char FIELD_SEPARATOR = '|';
    public static final char COMPONENT_SEPARATOR = '^';
    public static final char REPETITION_SEPARATOR = '~';

    private final String id;
    private final List<String> parts;

    private Segment(String id, List<String> parts) {
        this.id = id;
        this.parts = parts;
    }

    /**
     * 解析一个段。
     *
     * @param raw 不含换行符的单段文本
     */
    public static Segment parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new Hl7ParseException("段为空");
        }
        if (raw.length() < 3) {
            throw new Hl7ParseException("段长度不足 3 个字符，无法确定段 ID：" + raw);
        }
        String id = raw.substring(0, 3);
        if (!id.chars().allMatch(Character::isLetterOrDigit)) {
            throw new Hl7ParseException("段 ID 含非法字符：" + id);
        }
        // 用 -1 保留末尾空字段：PID|1||张三|| 结尾的空字段同样是信息
        List<String> parts = Arrays.asList(raw.split("\\|", -1));
        return new Segment(id, parts);
    }

    public String id() {
        return id;
    }

    public boolean isHeader() {
        return "MSH".equals(id);
    }

    /**
     * 取第 n 个字段（1 起）。字段不存在或为空时返回 {@code null}。
     *
     * 返回 null 而不是空字符串，是为了让调用方能区分"字段不存在"
     * 和"字段存在但为空"——在 HL7 里前者通常是消息不完整，
     * 后者常常是"信息确实没有"，处理方式不同。
     */
    public String field(int number) {
        if (number < 1) {
            throw new IllegalArgumentException("字段号从 1 开始，收到：" + number);
        }
        // MSH-1 就是分隔符本身，不体现在切分数组里
        if (isHeader() && number == 1) {
            return String.valueOf(FIELD_SEPARATOR);
        }
        int index = isHeader() ? number - 1 : number;
        if (index >= parts.size()) {
            return null;
        }
        String value = parts.get(index);
        return value.isEmpty() ? null : value;
    }

    /**
     * 取第 n 个字段的第 m 个分量（都从 1 起）。
     * 例如 PV1-3 = {@code WARD1^01^01}，分量 2 是 {@code 01}。
     */
    public String component(int fieldNumber, int componentNumber) {
        String value = field(fieldNumber);
        if (value == null) {
            return null;
        }
        String[] components = value.split("\\^", -1);
        int index = componentNumber - 1;
        if (index < 0 || index >= components.length) {
            return null;
        }
        String result = components[index];
        return result.isEmpty() ? null : result;
    }

    /** 取第 n 个字段的所有分量 */
    public List<String> components(int fieldNumber) {
        String value = field(fieldNumber);
        if (value == null) {
            return List.of();
        }
        return List.of(value.split("\\^", -1));
    }

    /** 取第 n 个字段的重复项（用 ~ 分隔），例如多个电话号码 */
    public List<String> repetitions(int fieldNumber) {
        String value = field(fieldNumber);
        if (value == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String item : value.split("~", -1)) {
            if (!item.isEmpty()) {
                result.add(item);
            }
        }
        return result;
    }

    /** 字段总数（含段 ID） */
    public int partCount() {
        return parts.size();
    }

    @Override
    public String toString() {
        return id + "(" + parts.size() + " parts)";
    }
}
