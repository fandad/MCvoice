package com.mcvoice.ttvoice;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ModConfig {
    public static final class Data {
        public boolean routeThroughVoiceChat = true;
        public boolean hearSelf = true;
        public String selectedVoice = "piper:zh_CN-huayan-medium";
        public boolean autoSpeak = false;
        public boolean viewHistory = true;
        public boolean lingerMode = false;
        public float volume = 1.0f;
        public float distance = 16.0f;
        public boolean externalTts = false;
        public String externalCommand = "";
        public boolean externalServiceTts = false;
        public float serviceVolume = 100.0f;
        public String serviceMode = "edge";
        public String serviceUrl = "edge-direct";
        public String serviceApiKey = "";
        public String serviceVoice = "zh-CN-XiaoyiNeural";
        public String serviceModel = "";

        /** 音频输出模式："game" 只游戏内（默认）、"device" 只送所选设备、"both" 两边都放。 */
        public String audioOutMode = "game";
        /** 目标输出设备名（AudioSystem 的 mixer 名），空 = 未选择。 */
        public String audioOutDevice = "";
        /** 发往该设备的音量，0~2（与游戏内音量独立）。 */
        public float audioOutVolume = 1.0f;

        /** 朗读前是否先翻译（0.3.0）。默认关闭，开了才会走网络。 */
        public boolean translateEnabled = false;
        /** 翻译目标语言（见 TranslateLang：en/ja/ko/…），默认英语。 */
        public String translateTarget = "en";
        /** 翻译线路："bing" = 免费（无需 key），"baidu" = 官方 API（需填 appid + 密钥）。 */
        public String translateProvider = "bing";
        /** 百度翻译开放平台的 appid / 密钥；只在本地配置里，不进日志。 */
        public String baiduAppId = "";
        public String baiduKey = "";
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
        .getConfigDir()
        .resolve(McVoiceConstants.MOD_ID + ".json");
    private static Data data = new Data();

    private ModConfig() {
    }

    public static Data get() {
        return data;
    }

    public static void load() {
        if (!Files.exists(CONFIG_PATH)) {
            data = new Data();
            save();
            return;
        }
        try {
            data = GSON.fromJson(Files.readString(CONFIG_PATH), Data.class);
            if (data == null) {
                data = new Data();
            }
        } catch (IOException | RuntimeException e) {
            McVoiceConstants.LOGGER.error("无法读取配置，将使用默认配置", e);
            data = new Data();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(data));
        } catch (IOException e) {
            McVoiceConstants.LOGGER.error("无法保存配置", e);
        }
    }

    public static void setAutoSpeak(boolean enabled) {
        data.autoSpeak = enabled;
        save();
    }

    public static boolean toggleAutoSpeak() {
        setAutoSpeak(!data.autoSpeak);
        return data.autoSpeak;
    }
}
