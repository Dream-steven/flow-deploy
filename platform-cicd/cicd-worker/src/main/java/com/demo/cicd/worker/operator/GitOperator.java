package com.demo.cicd.worker.operator;

import com.demo.cicd.common.constant.CredType;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.credential.CredentialSecret;
import com.demo.cicd.core.credential.CredentialService;
import com.demo.cicd.worker.executor.StageContext;
import com.demo.cicd.worker.log.LogWriter;
import org.eclipse.jgit.api.CloneCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.TextProgressMonitor;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * 代码拉取算子：JGit 6.10，显式分支/深度参数，回传 COMMIT_SHA/BRANCH。
 *
 * <p>P0 支持 HTTPS（匿名或用户名/密码）；GIT_SSH 暂不支持（明文提示）。</p>
 */
@Component
public class GitOperator {

    private final CredentialService credentialService;

    public GitOperator(CredentialService credentialService) {
        this.credentialService = credentialService;
    }

    public void fetch(StageContext ctx, LogWriter log) {
        String repoUrl = ctx.resolveTemplate(ctx.paramStr("repoUrl"));
        if (repoUrl == null || repoUrl.isBlank()) {
            throw new BizException(ErrorCode.STAGE_3108, "FETCH 缺少仓库地址 repoUrl");
        }
        String refType = ctx.paramStr("refType", "BRANCH");
        String refValue = ctx.resolveTemplate(ctx.paramStr("refValue", ctx.paramStr("defaultBranch", "main")));
        int depth = ctx.paramInt("depth", 0);

        Path workspace = Path.of(ctx.workspace());
        clean(workspace, log);

        log.out("开始拉取代码: " + repoUrl + " (" + refType + "=" + refValue + ", depth=" + depth + ")");
        try (Git git = doClone(ctx, repoUrl, refType, refValue, depth, workspace.toFile(), log)) {
            ObjectId head = git.getRepository().resolve("HEAD");
            String commitSha = head == null ? null : head.getName();
            String branch = git.getRepository().getBranch();

            ctx.putVar("COMMIT_SHA", commitSha == null ? "" : commitSha);
            ctx.putVar("BRANCH", branch == null ? refValue : branch);
            log.out("代码拉取完成 commit=" + commitSha + " branch=" + ctx.var("BRANCH"));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.STAGE_3108, "代码拉取失败: " + e.getMessage());
        }
    }

    private Git doClone(StageContext ctx, String repoUrl, String refType, String refValue, int depth,
                        File dir, LogWriter log) throws Exception {
        CloneCommand cmd = Git.cloneRepository()
                .setURI(repoUrl)
                .setDirectory(dir)
                .setCloneAllBranches(false)
                .setProgressMonitor(new TextProgressMonitor(new LogPrintWriter(log)));

        String credentialRef = ctx.paramStr("credentialRef");
        if (credentialRef != null && !credentialRef.isBlank()) {
            CredentialSecret cs = credentialService.getByRef(credentialRef);
            if (CredType.GIT_HTTPS.name().equalsIgnoreCase(cs.credType())) {
                String user = cs.username() == null ? "" : cs.username();
                cmd.setCredentialsProvider(new UsernamePasswordCredentialsProvider(user, cs.secret()));
            } else if (CredType.GIT_SSH.name().equalsIgnoreCase(cs.credType())) {
                throw new BizException(ErrorCode.STAGE_3108, "GIT_SSH 凭据暂不支持，请使用 GIT_HTTPS");
            }
        } else {
            // 公开仓库也可能被服务端先挑战一次认证，注册空凭据以支持匿名 clone
            cmd.setCredentialsProvider(new UsernamePasswordCredentialsProvider("", ""));
        }

        if (depth > 0) {
            cmd.setDepth(depth);
        }
        // TAG/COMMIT 用 HEAD 拉全量后 checkout；BRANCH 直接限定分支
        if ("BRANCH".equalsIgnoreCase(refType)) {
            cmd.setBranch("refs/heads/" + refValue);
        }
        return cmd.call();
    }

    private void clean(Path dir, LogWriter log) {
        if (!Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        } catch (IOException e) {
            log.err("清理工作区失败（将重试覆盖）: " + e.getMessage());
        }
    }

    /** 把 JGit 进度逐行转发到 LogWriter。 */
    private static final class LogPrintWriter extends Writer {
        private final LogWriter log;
        private final StringBuilder buf = new StringBuilder();

        LogPrintWriter(LogWriter log) {
            this.log = log;
        }

        @Override
        public void write(char[] cbuf, int off, int len) {
            for (int i = off; i < off + len; i++) {
                char c = cbuf[i];
                if (c == '\n' || c == '\r') {
                    flush();
                } else {
                    buf.append(c);
                }
            }
        }

        @Override
        public void flush() {
            if (buf.length() > 0) {
                log.out(buf.toString());
                buf.setLength(0);
            }
        }

        @Override
        public void close() {
            flush();
        }
    }
}
