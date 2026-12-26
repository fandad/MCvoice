package com.mcvoice.ttvoice.tts;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import com.mcvoice.ttvoice.McVoiceConstants;

import java.nio.file.Files;
import java.nio.file.Path;

public final class SherpaEngine implements TtsEngine {
    private final OfflineTts tts;
    private final int speakerId;

    public SherpaEngine(Voice voiceData) throws Exception {
        // sherpa 的 C++ 侧按 ANSI 读附属文件，含中文的路径会让 rule_fst / espeak-ng-data 打不开
        // （VITS 抛异常、Kokoro 直接结束进程）。这里先把整个模型目录镜像到 ASCII 临时目录，
        // 之后再按镜像后的路径构造 —— 与 PiperEngine.prepareFile 是同一个套路。
        Voice voice = stageIfNeeded(voiceData);
        OfflineTtsModelConfig modelConfig = (voice.getEngine() == Voice.Engine.KOKORO)
            ? buildKokoro(voice)
            : buildVits(voice);

        OfflineTtsConfig.Builder configBuilder = OfflineTtsConfig.builder()
            .setModel(modelConfig);
        String ruleFsts = findRuleFsts(voice.getModelPath());
        if (!ruleFsts.isBlank()) {
            configBuilder.setRuleFsts(ruleFsts);
        }
        OfflineTtsConfig config = configBuilder.build();
        this.tts = new OfflineTts(config);
        this.speakerId = voice.getSpeakerId();
    }

    /** 路径含非 ASCII 时镜像模型目录，并把 Voice 里所有指向该目录的路径改写成镜像路径。 */
    private static Voice stageIfNeeded(Voice voice) throws Exception {
        String modelPath = voice.getModelPath();
        if (modelPath == null || modelPath.isBlank() || AsciiPathStage.isAscii(modelPath)) {
            return voice;
        }
        Path modelFile = Path.of(modelPath).toAbsolutePath();
        Path modelDir = modelFile.getParent();
        if (modelDir == null) {
            return voice;
        }
        long start = System.nanoTime();
        Path staged = AsciiPathStage.stageIfNeeded(modelDir);
        if (staged == null || staged.equals(modelDir)) {
            return voice;
        }
        long millis = (System.nanoTime() - start) / 1_000_000L;
        McVoiceConstants.LOGGER.info(
            "模型目录含非 ASCII 字符，已镜像到 ASCII 临时目录（{} ms）：{} -> {}",
            millis, modelDir, staged);
        return new Voice(
            voice.getId(),
            voice.getDisplayName(),
            voice.getEngine(),
            remap(modelPath, modelDir, staged),
            remap(voice.getConfigPath(), modelDir, staged),
            remap(voice.getTokensPath(), modelDir, staged),
            remap(voice.getLexiconPath(), modelDir, staged),
            remap(voice.getDataDir(), modelDir, staged),
            voice.getSpeakerId(),
            remap(voice.getVoicesPath(), modelDir, staged),
            remap(voice.getDictDir(), modelDir, staged),
            voice.getLang()
        );
    }

    /** 把 {@code from} 目录下的路径改写为 {@code to} 下的同相对路径；目录外的路径原样返回。 */
    private static String remap(String path, Path from, Path to) {
        if (path == null || path.isBlank()) {
            return path == null ? "" : path;
        }
        try {
            Path original = Path.of(path).toAbsolutePath().normalize();
            Path base = from.toAbsolutePath().normalize();
            if (!original.startsWith(base)) {
                return path;
            }
            return to.resolve(base.relativize(original)).toAbsolutePath().toString();
        } catch (Exception e) {
            return path;
        }
    }

    private static OfflineTtsModelConfig buildVits(Voice voiceData) {
        OfflineTtsVitsModelConfig.Builder vits = OfflineTtsVitsModelConfig.builder()
            .setModel(voiceData.getModelPath())
            .setTokens(voiceData.getTokensPath());
        if (!voiceData.getLexiconPath().isBlank()) {
            vits.setLexicon(voiceData.getLexiconPath());
        }
        if (voiceData.getDataDir().endsWith("dict")) {
            vits.setDictDir(voiceData.getDataDir());
        } else if (!voiceData.getDataDir().isBlank()) {
            vits.setDataDir(voiceData.getDataDir());
        }
        return OfflineTtsModelConfig.builder()
            .setVits(vits.build())
            .setNumThreads(2)
            .build();
    }

    private static OfflineTtsModelConfig buildKokoro(Voice voiceData) {
        OfflineTtsKokoroModelConfig.Builder kokoro = OfflineTtsKokoroModelConfig.builder()
            .setModel(voiceData.getModelPath())
            .setVoices(voiceData.getVoicesPath())
            .setTokens(voiceData.getTokensPath());
        if (!voiceData.getLexiconPath().isBlank()) {
            kokoro.setLexicon(voiceData.getLexiconPath());
        }
        if (!voiceData.getDictDir().isBlank()) {
            kokoro.setDictDir(voiceData.getDictDir());
        }
        if (!voiceData.getDataDir().isBlank()) {
            kokoro.setDataDir(voiceData.getDataDir());
        }
        if (!voiceData.getLang().isBlank()) {
            kokoro.setLang(voiceData.getLang());
        }
        return OfflineTtsModelConfig.builder()
            .setKokoro(kokoro.build())
            .setNumThreads(2)
            .build();
    }

    private static String findRuleFsts(String modelPath) {
        if (modelPath == null || modelPath.isBlank()) {
            return "";
        }
        Path dir = Path.of(modelPath).getParent();
        if (dir == null) {
            return "";
        }
        StringBuilder paths = new StringBuilder();
        // Kokoro 多语言包随附的是带语言后缀的 FST（phone-zh.fst / date-zh.fst / number-zh.fst），
        // 只找通用名会让它一个都加载不到，数字和日期就被当成非中文交给 espeak 而读不出。
        for (String name : new String[]{
                "phone.fst", "date.fst", "number.fst", "rule.fst",
                "phone-zh.fst", "date-zh.fst", "number-zh.fst"}) {
            Path candidate = dir.resolve(name);
            if (!Files.isRegularFile(candidate)) {
                continue;
            }
            if (paths.length() > 0) {
                paths.append(',');
            }
            paths.append(candidate.toAbsolutePath());
        }
        return paths.toString();
    }

    @Override
    public short[] synthesize(String text) throws Exception {
        GeneratedAudio audio = tts.generate(text, speakerId, 1.0f);
        if (audio == null || audio.getSamples() == null || audio.getSamples().length == 0) {
            throw new IllegalStateException("Sherpa 没有生成音频");
        }
        return AudioUtil.resample(AudioUtil.floatToShort(audio.getSamples()), audio.getSampleRate());
    }

    @Override
    public void close() throws Exception {
        tts.release();
    }
}
