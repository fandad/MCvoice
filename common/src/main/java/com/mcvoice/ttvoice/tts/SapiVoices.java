package com.mcvoice.ttvoice.tts;

import com.mcvoice.ttvoice.McVoiceConstants;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Windows 系统声线（SAPI）。
 *
 * <p>0.2.8.1 起只列出**能读中文**的系统声线：以前把英文声线（例如
 * {@code Microsoft Zira Desktop - English (United States)}）也列进声线选择界面，
 * 选中后读中文只会得到一段近乎静音的音频（实测 5 个采样、峰值 0），
 * 用户看到的就是"有个声线选了没用"。
 *
 * <p>判定用的是 SAPI 的 {@code Language} 属性（LCID 十六进制），
 * 主语言 id 为 {@code 0x04} 即中文（含 0x0804 简中 / 0x0404 繁中 / 0x0C04 粤语 等）。
 * 属性读不到时退回英文判断，再不行就保留 —— 宁可多列一条，也不要把能用的藏起来。
 */
public final class SapiVoices {
    private static final String LIST_SCRIPT =
        "$voice = New-Object -ComObject SAPI.SpVoice; "
        + "$voice.GetVoices() | ForEach-Object { "
        + "$lang = ''; "
        + "try { $lang = [string]$_.GetAttribute('Language') } catch { }; "
        + "$lang + '|' + $_.GetDescription() }";
    private static final long CACHE_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final Object LOCK = new Object();
    /** SAPI 主语言 id：中文（LANG_CHINESE）。 */
    private static final int LANG_CHINESE = 0x04;
    private static volatile List<String> cached = List.of();
    private static volatile long cachedAt;

    private SapiVoices() {
    }

    public static List<String> list() {
        if (!isWindows()) {
            return List.of();
        }
        long now = System.nanoTime();
        List<String> current = cached;
        if (now - cachedAt < CACHE_NANOS) {
            return current;
        }
        synchronized (LOCK) {
            now = System.nanoTime();
            current = cached;
            if (now - cachedAt < CACHE_NANOS) {
                return current;
            }
            List<String> loaded = load();
            cached = List.copyOf(loaded);
            cachedAt = now;
            return loaded;
        }
    }

    private static List<String> load() {
        List<String> voices = new ArrayList<>();
        if (!isWindows()) {
            return voices;
        }
        try {
            Process process = new ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-Command", LIST_SCRIPT)
                .redirectErrorStream(true)
                .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String raw = line.trim();
                    if (raw.isBlank() || raw.equalsIgnoreCase("True")) {
                        continue;
                    }
                    int separator = raw.indexOf('|');
                    String language = separator < 0 ? "" : raw.substring(0, separator).trim();
                    String description = separator < 0 ? raw : raw.substring(separator + 1).trim();
                    if (description.isBlank()) {
                        continue;
                    }
                    if (!isChineseCapable(language, description)) {
                        McVoiceConstants.LOGGER.debug(
                            "跳过非中文的系统声线 {}（Language={}）", description, language);
                        continue;
                    }
                    voices.add(description);
                }
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (Exception e) {
            McVoiceConstants.LOGGER.warn("无法读取 Windows SAPI 声线", e);
        }
        return voices;
    }

    /**
     * 这条系统声线能不能读中文。
     * 先用 LCID 判定；读不到/Language 为空时按描述兜底；都无法判断时保留。
     */
    static boolean isChineseCapable(String language, String description) {
        String lang = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        if (!lang.isEmpty()) {
            String hex = lang.startsWith("0x") ? lang.substring(2) : lang;
            try {
                int lcid = Integer.parseInt(hex, 16);
                return (lcid & 0x3FF) == LANG_CHINESE;
            } catch (NumberFormatException ignored) {
                // 不是十六进制（少数驱动会给别的格式）→ 判断不了就保留
                return true;
            }
        }
        // Language 属性为空：只有描述明确写了英文才剔除，其余一律保留。
        String text = description == null ? "" : description.toLowerCase(Locale.ROOT);
        return !looksEnglish(text);
    }

    private static boolean looksEnglish(String text) {
        return text.contains("english") || text.contains("united states") || text.contains("united kingdom");
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }
}
