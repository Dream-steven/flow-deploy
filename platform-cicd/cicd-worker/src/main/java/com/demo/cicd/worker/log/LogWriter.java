package com.demo.cicd.worker.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 分片日志写入器（4MB 分片，[OUT]/[ERR] 标记，seq 全局递增）。
 *
 * <p>支持可选的实时回调 {@link Sink}：每写一行就回调一次，供 worker 发 MQ，
 * api 消费后转发到 WebSocket，实现毫秒级实时日志。</p>
 */
public class LogWriter implements AutoCloseable {

    /** 实时日志回调 */
    public interface Sink {
        void onLine(long seq, String source, long tsMillis, String text);
    }

    private static final Logger log = LoggerFactory.getLogger(LogWriter.class);

    private final Path dir;
    private final AtomicLong seq = new AtomicLong(0);
    private final Sink sink;
    private long totalBytes = 0;
    private Path current;
    private long currentSize = 0;
    /** 分片序号独立计数：不能由 currentSize 推导，否则回滚到 0 后会重复写同一分片 */
    private int shardNo = 1;
    private static final long SHARD_SIZE = 4L * 1024 * 1024;

    public LogWriter(String baseDir, Long executionId, String stageCode) {
        this(baseDir, executionId, stageCode, null);
    }

    public LogWriter(String baseDir, Long executionId, String stageCode, Sink sink) {
        this.dir = Paths.get(baseDir, String.valueOf(executionId), stageCode);
        this.sink = sink;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            log.warn("日志目录创建失败: {}", dir);
        }
        openShard();
    }

    public synchronized void out(String text) {
        write("OUT", text);
    }

    public synchronized void err(String text) {
        write("ERR", text);
    }

    private void write(String source, String text) {
        long lineSeq = seq.incrementAndGet();
        long tsMillis = System.currentTimeMillis();
        String ts = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").format(LocalDateTime.now());
        String line = String.format("[%s][%s] %s%n", ts, source, text);
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        if (currentSize + bytes.length > SHARD_SIZE) {
            shardNo++;
            openShard();
            currentSize = 0;
        }
        try {
            Files.write(current, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            currentSize += bytes.length;
            totalBytes += bytes.length;
        } catch (IOException e) {
            log.warn("日志写入失败: {}", e.getMessage());
        }
        if (sink != null) {
            try {
                sink.onLine(lineSeq, source, tsMillis, text);
            } catch (Exception e) {
                // 实时推送失败不影响日志落盘
                log.warn("日志实时回调失败: {}", e.getMessage());
            }
        }
    }

    public long lineCount() {
        return seq.get();
    }

    public long byteCount() {
        return totalBytes;
    }

    private void openShard() {
        current = dir.resolve("log-" + shardNo + ".log");
    }

    public Path dir() {
        return dir;
    }

    @Override
    public void close() {
    }
}
