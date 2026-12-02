package com.caishiwo.hl7;

import com.caishiwo.hl7.model.AdtMessage;
import com.caishiwo.hl7.model.MessageHeader;
import com.caishiwo.hl7.model.Patient;
import com.caishiwo.hl7.model.Visit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 命令行入口，只用于演示和手工排查。
 *
 * 用法：java -jar hl7-adt-parser.jar data/samples/adt-a01-inpatient.hl7
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            System.out.println("用法: java -jar hl7-adt-parser.jar <message.hl7>");
            return;
        }

        Path path = Path.of(args[0]);
        if (!Files.exists(path)) {
            System.out.println("文件不存在: " + path.toAbsolutePath());
            return;
        }

        String raw = Files.readString(path, StandardCharsets.UTF_8);
        AdtMessage message = new Hl7Parser().parse(raw);

        System.out.println("段数: " + Hl7Parser.preview(raw).size());
        System.out.println();

        MessageHeader h = message.header();
        System.out.println("[MSH] 消息头");
        System.out.println("  消息类型   " + h.messageType() + "^" + h.triggerEvent());
        System.out.println("  发送方     " + h.sendingApplication() + " / " + h.sendingFacility());
        System.out.println("  时间       " + h.timestamp());
        System.out.println("  控制 ID    " + h.controlId());
        System.out.println("  版本       " + h.version());
        System.out.println();

        Patient p = message.patient();
        if (p == null) {
            System.out.println("[PID] 缺失");
        } else {
            System.out.println("[PID] 患者");
            System.out.println("  患者 ID    " + p.patientId());
            System.out.println("  姓名       " + p.displayName());
            System.out.println("  性别       " + p.genderText());
            System.out.println("  出生日期   " + p.birthDate());
            System.out.println("  地址       " + p.address());
            System.out.println("  电话       " + p.phone());
            System.out.println();
        }

        Visit v = message.visit();
        if (v == null) {
            System.out.println("[PV1] 缺失");
        } else {
            System.out.println("[PV1] 就诊");
            System.out.println("  类型       " + v.patientClassText());
            System.out.println("  病区/床位  " + v.ward() + " / " + v.bed());
            System.out.println("  医生       " + v.attendingDoctorName() + " (" + v.attendingDoctorId() + ")");
            System.out.println("  就诊流水号 " + v.visitNumber());
            System.out.println();
        }

        if (message.hasWarnings()) {
            System.out.println("[警告] " + message.warnings().size() + " 条");
            message.warnings().forEach(w -> System.out.println("  - " + w));
        }
    }
}
