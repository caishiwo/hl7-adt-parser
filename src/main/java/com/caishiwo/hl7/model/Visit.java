package com.caishiwo.hl7.model;

/**
 * 就诊信息（PV1 段）。
 *
 * @param patientClass 患者类型：I=住院 O=门诊 E=急诊
 * @param ward         病区（PV1-3 第 1 分量）
 * @param bed          床位（PV1-3 第 3 分量）
 */
public record Visit(
        String patientClass,
        String ward,
        String bed,
        String attendingDoctorId,
        String attendingDoctorName,
        String visitNumber
) {

    public String patientClassText() {
        if (patientClass == null) {
            return null;
        }
        return switch (patientClass) {
            case "I" -> "住院";
            case "O" -> "门诊";
            case "E" -> "急诊";
            default -> patientClass;
        };
    }
}
