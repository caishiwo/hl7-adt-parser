package com.caishiwo.hl7.model;

import java.time.LocalDate;

/**
 * 患者信息（PID 段）。
 *
 * 姓名拆成 family / given 两段，而不是直接存一个字符串：
 * HL7 的 PID-5 就是「姓^名」的结构，拆开存才不会在中文（张三）、
 * 英文（SMITH^JOHN）两种写法上丢掉信息。展示时用 {@link #displayName()} 拼回去。
 *
 * @param patientId 患者主索引号（PID-3 第一分量）
 * @param gender    性别代码，HL7 原值：M=男 F=女 O=其他 U=未知
 */
public record Patient(
        String patientId,
        String familyName,
        String givenName,
        LocalDate birthDate,
        String gender,
        String address,
        String phone
) {

    /** 中文习惯姓名：姓在前直接拼接；英文会缺空格，本项目只服务中文场景 */
    public String displayName() {
        if (familyName == null) {
            return givenName;
        }
        if (givenName == null) {
            return familyName;
        }
        return familyName + givenName;
    }

    /** 性别中文（未知返回 null，不猜） */
    public String genderText() {
        if (gender == null) {
            return null;
        }
        return switch (gender) {
            case "M" -> "男";
            case "F" -> "女";
            case "O" -> "其他";
            case "U" -> "未知";
            default -> gender;
        };
    }
}
