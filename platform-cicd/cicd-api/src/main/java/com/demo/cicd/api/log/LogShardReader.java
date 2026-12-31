package com.demo.cicd.api.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 日志分片读取器：控制面按 offset 读取 worker 落盘的分片日志。
 *
 * <p>日志行格式（见 cicd-worker LogWriter）：{@code [HH:mm:ss.SSS][OUT] 文本}。
 * offset 以“行号”为单位（0 表示第一行），跨分片连续；返回值中的 seq 为 1 起始的行号，
 * 与 WebSocket 实时推送的 seq 对齐，前端可按 seq 去重。</p>
 */
@Component
public class LogShardReader {

    private static final Logger log = LoggerFactory.getLogger(LogShardReader.class);

    private static final Pattern LINE = Pattern.compile(
            "^\\[([0-9]{2}:[0-9]{2}:[0-9]{2}(?:\\.([0-9]{1,3}))?)](?:\\[(OUT|ERR)])?(.*)$");

    private static final int DEFAULT_LIMIT = 500;
    private static final int MAX_LIMIT = 2000;

    /** worker 的 work-dir；单机联调时两边需指向同一目录，部署时挂共享卷 */
    @Value("${cicd.log.work-dir:./workdir}")
    private String workDir;

    public Path stageDir(Long executionId, String stageCode, String logDirFromDb) {
        if (logDirFromDb != null && !logDirFromDb.isBlank()) {
            return Paths.get(logDirFromDb);
        }
        return Paths.get(workDir, String.valueOf(executionId), stageCode);
    }

    public Map<String, Object> read(Path dir, long offset, int limit, String grep) {
        int effectiveLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        long from = Math.max(0, offset);

        List<Map<String, Object>> lines = new ArrayList<>();
        boolean degraded = false;
        long consumed = 0;
        boolean hasMore = false;
        long index = 0; // 已完成扫描并计数的行数

        List<Path> shards = shards(dir);
        if (shards.isEmpty()) {
            degraded = true;
        }

        outer:
        for (Path shard : shards) {
            try (Stream<String> stream = Files.lines(shard, StandardCharsets.UTF_8)) {
                Iterator<String> it = stream.iterator();
                while (it.hasNext()) {
                    String raw = it.next();
                    if (index < from) {
                        index++;
                        continue;
                    }
                    if (lines.size() >= effectiveLimit) {
                        hasMore = true;
                        break outer;
                    }
                    index++;
                    consumed++;
                    String text = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
                    if (grep != null && !grep.isBlank() && !text.contains(grep)) {
                        continue;
                    }
                    lines.add(parse(index, text));
                }
            } catch (IOException e) {
                log.warn("日志分片读取失败 {}: {}", shard, e.getMessage());
                degraded = true;
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("lines", lines);
        data.put("nextOffset", from + consumed);
        data.put("hasMore", hasMore);
        data.put("degraded", degraded);
        return data;
    }

    /** 分片文件按 log-1.log、log-2.log … 的数字顺序排列 */
    private List<Path> shards(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".log"))
                    .sorted(Comparator.comparingInt(this::shardNo).thenComparing(p -> p.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            log.warn("日志目录枚举失败 {}: {}", dir, e.getMessage());
            return List.of();
        }
    }

    private int shardNo(Path path) {
        String name = path.getFileName().toString();
        Matcher m = Pattern.compile("[0-9]+").matcher(name);
        return m.find() ? Integer.parseInt(m.group()) : 0;
    }

    private Map<String, Object> parse(long seq, String text) {
        Map<String, Object> line = new LinkedHashMap<>();
        Matcher m = LINE.matcher(text);
        String source = "OUT";
        String body = text;
        long ts = System.currentTimeMillis();
        if (m.matches()) {
            if (m.group(3) != null) {
                source = m.group(3);
            }
            body = m.group(4) == null ? "" : m.group(4);
            ts = parseTs(m.group(1), m.group(2));
        }
        line.put("seq", seq);
        line.put("source", source);
        line.put("ts", ts);
        line.put("text", body);
        return line;
    }

    /** 日志行只有时分秒，日期按当天补全 */
    private long parseTs(String hms, String millis) {
        try {
            int hour = Integer.parseInt(hms.substring(0, 2));
            int minute = Integer.parseInt(hms.substring(3, 5));
            int second = Integer.parseInt(hms.substring(6, 8));
            int ms = 0;
            if (millis != null) {
                ms = Integer.parseInt(millis.length() == 3 ? millis : millis + "0".repeat(3 - millis.length()));
            }
            return LocalTime.of(hour, minute, second, ms * 1_000_000)
                    .atDate(LocalDate.now())
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli();
        } catch (RuntimeException e) {
            return System.currentTimeMillis();
        }
    }
}
