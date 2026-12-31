package com.demo.cicd.worker.executor;

import com.demo.cicd.common.constant.CredType;
import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.credential.CredentialSecret;
import com.demo.cicd.core.credential.CredentialService;
import com.demo.cicd.worker.log.LogWriter;
import com.demo.cicd.worker.operator.SshOperator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * DEPLOY：真实 SSH 部署。SSH 到目标主机，执行 docker pull / rm / run，并按健康检查确认容器运行。
 *
 * <p>params：mode=SSH（K8S 暂未实现）；credentialRef=SSH_HOST 凭证；
 * ssh={
 *   host, port, containerName,
 *   networkMode: bridge|host（默认 bridge）,
 *   restartPolicy: no|always|on-failure|unless-stopped（默认 no）,
 *   volumes: ["源:目标[:ro]", ...]（可选，host 网络下挂载宿主机目录）,
 *   hostPort, containerPort, env{...}
 * }；
 * healthCheck={type:DOCKER|HTTP, waitSeconds, intervalSeconds, path}。</p>
 */
@Component
public class DeployExecutor implements StageExecutor {

    private final SshOperator sshOperator;
    private final CredentialService credentialService;

    public DeployExecutor(SshOperator sshOperator, CredentialService credentialService) {
        this.sshOperator = sshOperator;
        this.credentialService = credentialService;
    }

    @Override
    public StageCode supports() {
        return StageCode.DEPLOY;
    }

    @Override
    public void execute(StageContext ctx, LogWriter log) {
        String mode = ctx.paramStr("mode", "SSH");
        if (!"SSH".equalsIgnoreCase(mode)) {
            throw new BizException(ErrorCode.STAGE_3108, "DEPLOY 当前仅支持 SSH，收到 mode=" + mode);
        }
        String image = ctx.var("IMAGE");
        if (image == null || image.isBlank()) {
            throw new BizException(ErrorCode.STAGE_3106, "变量未定义: IMAGE");
        }

        String credentialRef = ctx.paramStr("credentialRef");
        CredentialSecret cs = credentialService.getByRef(credentialRef);
        if (!CredType.SSH_HOST.name().equalsIgnoreCase(cs.credType())) {
            throw new BizException(ErrorCode.STAGE_3108, "DEPLOY 需要 SSH_HOST 凭证，收到 " + cs.credType());
        }

        Map<String, Object> ssh = rawMap(ctx.param("ssh"));
        Map<String, Object> hc = rawMap(ctx.param("healthCheck"));

        String host = str(ssh, "host");
        int port = intVal(ssh, "port", 22);
        String containerName = str(ssh, "containerName", ctx.pipelineKey());
        String networkMode = str(ssh, "networkMode", "bridge");
        String restartPolicy = str(ssh, "restartPolicy", "");
        int hostPort = intVal(ssh, "hostPort", 8081);
        int containerPort = intVal(ssh, "containerPort", 8081);
        List<String> volumes = strList(ssh.get("volumes"));
        // 自我替换：目标容器正是执行本次部署的 worker 自己时，同步 rm -f 会把执行者杀掉，
        // 因此改为把脚本落到远端后台执行（延迟若干秒），worker 先回报成功再被替换。
        boolean selfReplace = boolVal(ssh, "selfReplace", false);

        String script = buildScript(image, containerName, networkMode, restartPolicy,
                hostPort, containerPort, volumes, ssh, hc);
        log.out("开始 SSH 部署 host=" + host + ":" + port + " 用户=" + cs.username()
                + " 容器=" + containerName + " 网络=" + networkMode + " 重启策略="
                + (restartPolicy == null || restartPolicy.isBlank() ? "no" : restartPolicy)
                + " 镜像=" + image);
        if (selfReplace) {
            int delay = intVal(ssh, "selfReplaceDelaySeconds", 10);
            String remoteScript = "/opt/cicd/self-deploy-" + containerName + ".sh";
            String remoteLog = "/opt/cicd/self-deploy-" + containerName + ".log";
            String wrapper = "set -e\n"
                    + "cat > " + remoteScript + " <<'CICD_SELF_EOF'\n"
                    + "sleep " + delay + "\n"
                    + script
                    + "CICD_SELF_EOF\n"
                    + "setsid nohup bash " + remoteScript + " > " + remoteLog + " 2>&1 < /dev/null &\n"
                    + "echo \"self-deploy script launched: " + remoteScript + " (delay " + delay + "s)\"\n";
            int exit = sshOperator.exec(host, port, cs.username(), cs.secret(), wrapper, log);
            if (exit != 0) {
                throw new BizException(ErrorCode.STAGE_3108, "自我替换部署脚本下发失败 exit=" + exit);
            }
            log.out("自我替换模式：脚本已后台启动，" + delay + " 秒后替换容器 " + containerName
                    + "；部署输出见 " + remoteLog);
            return;
        }
        int exit = sshOperator.exec(host, port, cs.username(), cs.secret(), script, log);
        if (exit != 0) {
            throw new BizException(ErrorCode.STAGE_3108, "SSH 部署失败 exit=" + exit);
        }
        log.out("SSH 部署完成 " + host + " 容器=" + containerName);
    }

    private boolean boolVal(Map<String, Object> m, String key, boolean def) {
        Object o = m.get(key);
        if (o instanceof Boolean b) {
            return b;
        }
        return o == null ? def : Boolean.parseBoolean(String.valueOf(o));
    }

    private String buildScript(String image, String containerName, String networkMode, String restartPolicy,
                               int hostPort, int containerPort, List<String> volumes,
                               Map<String, Object> ssh, Map<String, Object> hc) {
        StringBuilder runFlags = new StringBuilder();
        runFlags.append("docker run -d --name '").append(containerName).append('\'');

        if ("host".equalsIgnoreCase(networkMode)) {
            runFlags.append(" --network host");
        } else {
            runFlags.append(" -p ").append(hostPort).append(':').append(containerPort);
        }

        if (restartPolicy != null && !restartPolicy.isBlank() && !"no".equalsIgnoreCase(restartPolicy)) {
            runFlags.append(" --restart ").append(restartPolicy);
        }

        if (volumes != null) {
            for (String v : volumes) {
                if (v != null && !v.isBlank()) {
                    runFlags.append(" -v '").append(v).append('\'');
                }
            }
        }

        Map<String, Object> env = rawMap(ssh.get("env"));
        env.forEach((k, v) -> runFlags.append(" -e '").append(k).append('=').append(v).append('\''));

        int interval = intVal(hc, "intervalSeconds", 5);
        int waitSeconds = intVal(hc, "waitSeconds", 20);
        int rounds = Math.max(1, waitSeconds / Math.max(1, interval));

        return "set +e\n"
                + "IMAGE='" + image + "'\n"
                + "NAME='" + containerName + "'\n"
                + "echo '== 拉取镜像 ' \"$IMAGE\"\n"
                + "docker pull \"$IMAGE\"\n"
                + "echo '== 清理旧容器 ' \"$NAME\"\n"
                + "docker rm -f \"$NAME\" 2>/dev/null\n"
                + "echo '== 启动容器 ' \"$NAME\"\n"
                + runFlags + " \"$IMAGE\"\n"
                + "if [ $? -ne 0 ]; then echo 'docker run 失败'; exit 1; fi\n"
                + "for i in $(seq 1 " + rounds + "); do\n"
                + "  sleep " + interval + "\n"
                + "  state=$(docker inspect -f '{{.State.Status}}' \"$NAME\" 2>/dev/null || echo missing)\n"
                + "  echo \"健康检查[$i/" + rounds + "] state=$state\"\n"
                + "  if [ \"$state\" != \"running\" ]; then\n"
                + "    echo '== 容器未保持运行，日志 =='\n"
                + "    docker logs --tail 80 \"$NAME\" 2>/dev/null\n"
                + "    exit 1\n"
                + "  fi\n"
                + "done\n"
                + "echo '== 部署成功，容器运行中 =='\n"
                + "docker ps --filter \"name=$NAME\" --format '{{.Names}}  {{.Status}}  {{.Ports}}'\n"
                + "exit 0\n";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> rawMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : Map.of();
    }

    private String str(Map<String, Object> m, String key) {
        Object o = m.get(key);
        return o == null ? null : String.valueOf(o);
    }

    private String str(Map<String, Object> m, String key, String def) {
        String v = str(m, key);
        return v == null || v.isBlank() ? def : v;
    }

    private int intVal(Map<String, Object> m, String key, int def) {
        Object o = m.get(key);
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    private List<String> strList(Object o) {
        if (!(o instanceof List<?> l)) {
            return new ArrayList<>();
        }
        List<String> out = new ArrayList<>();
        for (Object item : l) {
            if (item != null) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }
}
