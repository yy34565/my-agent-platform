package com.example.myagent.skill;

import cn.hutool.core.util.StrUtil;
import com.example.myagent.domain.AiSkill;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.script.Bindings;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 动态技能脚本执行器，按 scriptType 路由到三种模式：
 * <ul>
 *   <li>SOP / PROMPT / MARKDOWN：纯文本业务规范，直接把规约 + 参数上下文回传给模型</li>
 *   <li>PYTHON：写入临时 .py 文件，独立子进程执行，10 秒硬超时，stdout 作为结果</li>
 *   <li>GROOVY / JAVASCRIPT：JSR-223 引擎执行；JDK 21 无 Nashorn 时安全降级回显</li>
 * </ul>
 * 注意：这是本地学习用沙箱，生产环境必须做更强的隔离（容器 / 权限限制 / 资源配额）。
 */
@Slf4j
@Component
public class SkillScriptExecutor {

    private static final int TIMEOUT_SECONDS = 10;
    private final ScriptEngineManager scriptEngineManager = new ScriptEngineManager();
    private volatile List<String> pythonCommand;

    public String execute(AiSkill skill, String arguments) {
        String type = StrUtil.blankToDefault(skill.getScriptType(), "SOP").toUpperCase();
        String code = StrUtil.blankToDefault(skill.getScriptCode(), "");

        if (type.equals("SOP") || type.equals("PROMPT") || type.equals("MARKDOWN")) {
            return "【SOP 业务规范指引】\n" + code
                    + (StrUtil.isNotBlank(arguments) ? "\n\n【本次上下文参数】:\n" + arguments : "");
        }
        if (type.equals("PYTHON")) {
            return executePython(code, arguments);
        }
        return executeJsr223(type, code, arguments);
    }

    private String executePython(String code, String arguments) {
        List<String> cmd = detectPythonCommand();
        if (cmd == null) {
            return "未找到可用的 Python 解释器，无法执行 PYTHON 技能";
        }
        Path tmpFile = null;
        try {
            tmpFile = Files.createTempFile("skill_sandbox_", ".py");
            // 预置常用库与 arguments 变量，兼容原项目技能写法：params = json.loads(arguments)
            String preamble = "import json, sys, math, datetime\narguments = "
                    + pythonStringLiteral(StrUtil.nullToDefault(arguments, "")) + "\n";
            Files.writeString(tmpFile, preamble + code, StandardCharsets.UTF_8);

            List<String> command = new java.util.ArrayList<>(cmd);
            command.add(tmpFile.toString());
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            // 与 MCP stdio 同理：Windows 下 Python 默认 gbk 输出，统一切到 UTF-8
            pb.environment().putIfAbsent("PYTHONIOENCODING", "utf-8");
            pb.environment().putIfAbsent("PYTHONUTF8", "1");
            Process process = pb.start();

            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return "技能执行超时（>" + TIMEOUT_SECONDS + "s），已强制终止子进程";
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            return StrUtil.blankToDefault(output, "技能执行完成，无标准输出");
        } catch (Exception e) {
            log.error("[SkillScriptExecutor] Python 沙箱执行失败", e);
            return "Python 沙箱执行异常: " + e.getMessage();
        } finally {
            if (tmpFile != null) {
                try {
                    Files.deleteIfExists(tmpFile);
                } catch (Exception ignored) {
                    // ignore
                }
            }
        }
    }

    /** 探测系统可用的 Python 解释器（Windows 优先 py -3，其次 python / python3） */
    private List<String> detectPythonCommand() {
        if (pythonCommand != null) {
            return pythonCommand;
        }
        List<List<String>> candidates = Arrays.asList(
                List.of("py", "-3"),
                List.of("python"),
                List.of("python3")
        );
        for (List<String> candidate : candidates) {
            try {
                List<String> probe = new java.util.ArrayList<>(candidate);
                probe.add("-c");
                probe.add("print(1)");
                Process p = new ProcessBuilder(probe).redirectErrorStream(true).start();
                if (p.waitFor(3, TimeUnit.SECONDS) && p.exitValue() == 0) {
                    pythonCommand = candidate;
                    log.info("[SkillScriptExecutor] 使用 Python 解释器: {}", String.join(" ", candidate));
                    return candidate;
                }
                p.destroyForcibly();
            } catch (Exception ignored) {
                // 尝试下一个候选
            }
        }
        return null;
    }

    /** 把 Java 字符串安全转成 Python 字符串字面量，避免换行/引号/反斜杠破坏脚本 */
    private String pythonStringLiteral(String s) {
        return "\"" + s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r") + "\"";
    }

    private String executeJsr223(String type, String code, String arguments) {
        try {
            ScriptEngine engine = scriptEngineManager.getEngineByName(type.toLowerCase());
            if (engine == null) {
                return String.format("【沙箱模拟执行 - %s】收到入参: %s, 源码长度: %d 字符（JDK 21 无内置 JSR-223 引擎）",
                        type, arguments, code.length());
            }
            Bindings bindings = engine.createBindings();
            bindings.put("arguments", arguments);
            Object result = engine.eval(code, bindings);
            return result != null ? result.toString() : "Skill Execution Succeeded.";
        } catch (Exception e) {
            return "沙箱脚本执行异常: " + e.getMessage();
        }
    }
}
