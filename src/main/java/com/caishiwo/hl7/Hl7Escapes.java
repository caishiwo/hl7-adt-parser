package com.caishiwo.hl7;

/**
 * HL7 转义序列编解码。
 *
 * HL7 用反斜杠包起来的字母表示"不该出现在数据里的字符"：
 *   \F\ → |    \S\ → ^    \R\ → ~    \E\ → \    \T\ → &
 * 否则患者姓名里真有 "^"，解析器会把一个名字当成两个分量。
 *
 * 编码字符本身由 MSH-2 指定，标准值是 ^~\&，理论上可以是别的字符。
 * 这里按规范从 MSH-2 读取，而不是写死。
 *
 * 未实现：\X..\ 十六进制、\Z..\ 自定义，遇到时原样保留（宁可留原文，不可猜错）。
 */
public record Hl7Escapes(char component, char repetition, char escape, char subComponent) {

    public static final Hl7Escapes DEFAULT = new Hl7Escapes('^', '~', '\\', '&');

    public static Hl7Escapes fromEncodingChars(String chars) {
        if (chars == null || chars.length() < 4) {
            return DEFAULT;
        }
        return new Hl7Escapes(chars.charAt(0), chars.charAt(1), chars.charAt(2), chars.charAt(3));
    }

    /** 把转义序列还原成真实字符 */
    public String decode(String text) {
        if (text == null || text.indexOf(escape) < 0) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char current = text.charAt(i);
            // 形如 \F\ 的三字符序列
            if (current == escape && i + 2 < text.length() && text.charAt(i + 2) == escape) {
                String replacement = switch (text.charAt(i + 1)) {
                    case 'F' -> "|";
                    case 'S' -> "^";
                    case 'R' -> "~";
                    case 'E' -> "\\";
                    case 'T' -> "&";
                    default -> null;
                };
                if (replacement != null) {
                    sb.append(replacement);
                    i += 3;
                    continue;
                }
            }
            sb.append(current);
            i++;
        }
        return sb.toString();
    }
}
