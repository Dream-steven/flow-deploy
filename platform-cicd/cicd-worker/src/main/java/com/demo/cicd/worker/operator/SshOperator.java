package com.demo.cicd.worker.operator;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.worker.log.LogWriter;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * SSH 远程执行算子（JSch）：连接远程主机执行 shell 脚本，stdout/stderr 流式转发到阶段日志。
 *
 * <p>用于 DEPLOY 阶段把镜像部署到远端主机（docker pull / run + 健康检查）。</p>
 */
@Component
public class SshOperator {

    public int exec(String host, int port, String username, String password,
                    String command, LogWriter log) {
        JSch jsch = new JSch();
        Session session = null;
        ChannelExec channel = null;
        try {
            session = jsch.getSession(username, host, port);
            session.setPassword(password);
            session.setConfig("StrictHostKeyChecking", "no");
            session.setConfig("PreferredAuthentications", "password,keyboard-interactive");
            session.setTimeout(20000);
            session.connect(20000);

            channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(command);
            channel.setInputStream(null);
            ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
            channel.setErrStream(errBuf);
            channel.connect(20000);

            InputStream in = channel.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                log.out(line);
            }
            // 等待命令结束
            while (!channel.isClosed()) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            String err = errBuf.toString(StandardCharsets.UTF_8);
            if (err != null && !err.isBlank()) {
                for (String l : err.split("\n")) {
                    log.err(l);
                }
            }
            int exit = channel.getExitStatus();
            log.out("SSH 远程命令退出码=" + exit);
            return exit;
        } catch (Exception e) {
            throw new BizException(ErrorCode.STAGE_3108, "SSH 连接/执行失败: " + e.getMessage());
        } finally {
            if (channel != null) {
                channel.disconnect();
            }
            if (session != null) {
                session.disconnect();
            }
        }
    }
}
