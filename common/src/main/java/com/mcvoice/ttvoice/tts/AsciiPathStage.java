package com.mcvoice.ttvoice.tts;

import com.mcvoice.ttvoice.McVoiceConstants;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * 把「路径里含非 ASCII 字符」的 sherpa 模型目录镜像到纯 ASCII 临时目录。
 *
 * <p><b>为什么必须这样做</b>（0.2.8.1 实测，脱离游戏的最小复现见 {@code .rel\audit\PathEncodingTest.java}）：
 * sherpa-onnx 的 C++ 侧用窄字符路径读附属文件，Windows 上按 ANSI 解释，含中文的路径会读不到：
 * <ul>
 *   <li>VITS 类模型：{@code rule_fsts}（phone/date/number/rule.fst）打不开 →
 *       {@code OfflineTts_newFromFile} 抛异常 → 声线选了没声音（但进程还在）。</li>
 *   <li>Kokoro：{@code espeak-ng-data} 打不开 → espeak 回退到 {@code /usr/share/espeak-ng-data}
 *       并直接让**进程退出**（实测 exit=1、无 hs_err、Java 层 catch 不到）。</li>
 * </ul>
 * 模型本体 / tokens / lexicon / dict 用含中文的路径是能正常打开的（实测），所以只要把
 * <b>整个目录</b>镜像过去最省心：一次复制、之后按大小跳过，不再逐文件猜哪个路径敏感。
 *
 * <p>PiperEngine 早就有同样的做法（它只镜像 model + json 两个文件），这里沿用同一套
 * 临时目录（{@code <tmp>/mcvoice-models}），避免多占地方。
 */
final class AsciiPathStage {
    /** 镜像状态：0=未尝试，1=目录本来就是 ASCII，2=已镜像。 */
    private static volatile int lastState = 0;

    private AsciiPathStage() {
    }

    /**
     * 目录路径是否全是 ASCII。{@code null} 视为 ASCII（调用方另有空值判断）。
     */
    static boolean isAscii(String value) {
        if (value == null) {
            return true;
        }
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 127) {
                return false;
            }
        }
        return true;
    }

    /**
     * 需要的话把 {@code modelDir} 镜像到 ASCII 目录，返回应当使用的目录。
     * 目录本来就是 ASCII 时原样返回（不复制任何文件）。
     */
    static Path stageIfNeeded(Path modelDir) throws IOException {
        if (modelDir == null) {
            return null;
        }
        String absolute = modelDir.toAbsolutePath().toString();
        if (isAscii(absolute)) {
            lastState = 1;
            return modelDir;
        }
        Path staged = runtimeRoot().resolve("sherpa")
            .resolve(safeName(modelDir) + "-" + hash8(absolute));
        copyTree(modelDir, staged);
        lastState = 2;
        return staged;
    }

    /** 最近一次 {@link #stageIfNeeded} 的结果：1=本来就是 ASCII，2=做了镜像，0=还没调用过。 */
    static int lastState() {
        return lastState;
    }

    private static Path runtimeRoot() throws IOException {
        String[] candidates = {
            System.getProperty("java.io.tmpdir"),
            System.getProperty("user.home")
        };
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank() && isAscii(candidate)) {
                Path root = Path.of(candidate, "mcvoice-models");
                Files.createDirectories(root);
                return root;
            }
        }
        Path root = Path.of(System.getProperty("java.io.tmpdir"), "mcvoice-models");
        Files.createDirectories(root);
        McVoiceConstants.LOGGER.warn("临时目录路径也含非 ASCII 字符，sherpa 模型可能仍然打不开：{}", root);
        return root;
    }

    /** 逐文件镜像：目标已存在且大小相同就跳过，所以重复调用很便宜。 */
    private static void copyTree(Path source, Path target) throws IOException {
        Files.createDirectories(target);
        try (var stream = Files.walk(source)) {
            for (Path path : (Iterable<Path>) stream::iterator) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                    continue;
                }
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                long size = Files.size(path);
                if (Files.isRegularFile(destination) && Files.size(destination) == size) {
                    continue;
                }
                Files.createDirectories(destination.getParent());
                Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
                Files.copy(path, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static String safeName(Path dir) {
        Path name = dir.getFileName();
        if (name == null) {
            return "model";
        }
        StringBuilder builder = new StringBuilder();
        for (char c : name.toString().toCharArray()) {
            builder.append(c < 128 && Character.isLetterOrDigit(c) ? c : '_');
        }
        return builder.length() == 0 ? "model" : builder.toString();
    }

    /** 用源路径的 SHA-256 前 8 位区分不同实例下的同名模型。 */
    private static String hash8(String absolutePath) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(absolutePath.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                builder.append(String.format(Locale.ROOT, "%02x", digest[i]));
            }
            return builder.toString();
        } catch (Exception e) {
            return "pathhash";
        }
    }
}
