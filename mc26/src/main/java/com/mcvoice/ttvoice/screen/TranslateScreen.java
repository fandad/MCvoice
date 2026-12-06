package com.mcvoice.ttvoice.screen;

import com.mcvoice.ttvoice.ModConfig;
import com.mcvoice.ttvoice.translate.TranslateLang;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 翻译设置（0.3.0）：朗读前把文字翻成目标语言。
 *
 * <p>按用户决定：目标语言可选（默认英语）、源语言自动检测；免费线路是微软 Bing（不需要 key），
 * 百度走官方 API（需要自己填 appid + 密钥，网页版已被反爬封死，见 {@code BaiduApiTranslator}）。
 *
 * <p>布局遵循项目约定：标题固定在最上方，正文从 {@code LIST_TOP} 开始、可滚动；
 * {@code contentBottomY} 只用**未滚动**的内容坐标计算，绝不让 {@code scrollY} 参与，
 * 否则会越滚上限越小、永远到不了底（HANDOFF §5 第 20 条）。
 */
public class TranslateScreen extends Screen {
    private static final int ROW_STEP = 22;
    private static final int LIST_TOP = 38;
    private static final int BOTTOM_RESERVE = 96;
    /** 说明文字的行数上限（实际行数由 font.wordWrapHeight 计算，给足余量防止溢出）。 */
    private static final int MAX_NOTE_ROWS = 12;

    private final Screen parent;
    private EditBox appIdBox;
    private EditBox keyBox;
    private int scrollY;
    private int maxScrollY;

    public TranslateScreen(Screen parent) {
        super(Component.translatable("config.mcvoice.translate.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int buttonWidth = Math.min(360, width - 40);
        int x = centerX - buttonWidth / 2;

        addRenderableWidget(new StringWidget(x, 14 - scrollY, buttonWidth, 20,
            Component.translatable("config.mcvoice.translate.title"), font));

        int y = LIST_TOP - scrollY;

        Button enable = Button.builder(enableLabel(), button -> {
                ModConfig.get().translateEnabled = !ModConfig.get().translateEnabled;
                ModConfig.save();
                rebuildWidgets();
            })
            .pos(x, y).size(buttonWidth, 20).build();
        enable.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.translate.enable.tooltip")));
        addRenderableWidget(enable);
        y += ROW_STEP;

        Button target = Button.builder(targetLabel(), button -> {
                TranslateLang.Lang next = TranslateLang.next(ModConfig.get().translateTarget);
                ModConfig.get().translateTarget = next.code();
                ModConfig.save();
                rebuildWidgets();
            })
            .pos(x, y).size(buttonWidth, 20).build();
        target.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.translate.target.tooltip")));
        addRenderableWidget(target);
        y += ROW_STEP;

        Button provider = Button.builder(providerLabel(), button -> {
                boolean toBaidu = !"baidu".equalsIgnoreCase(ModConfig.get().translateProvider);
                ModConfig.get().translateProvider = toBaidu ? "baidu" : "bing";
                ModConfig.save();
                rebuildWidgets();
            })
            .pos(x, y).size(buttonWidth, 20).build();
        provider.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.translate.provider.tooltip")));
        addRenderableWidget(provider);
        y += ROW_STEP;

        // 黄字：非英语目标语言需要对应语音模型（用户 2026-12-06 实测后要求加）。
        // 行数按实际宽度算（font.wordWrapHeight），**不能**写死 2 行，否则会被截成省略号。
        Component warnText = Component.translatable("config.mcvoice.translate.voice.hint").withColor(0xFFFF55);
        MultiLineTextWidget warning = new MultiLineTextWidget(warnText, font);
        warning.setX(x);
        warning.setY(y);
        warning.setMaxWidth(buttonWidth);
        warning.setMaxRows(MAX_NOTE_ROWS);
        warning.setCentered(false);
        addRenderableWidget(warning);
        y += font.wordWrapHeight(warnText, buttonWidth) + 4;

        boolean baidu = "baidu".equalsIgnoreCase(ModConfig.get().translateProvider);
        // 百度才需要 appid / 密钥；Bing 模式不显示这两行，页面在默认高度下不用滚动就能看全。
        if (baidu) {
            addRenderableWidget(new StringWidget(x, y, buttonWidth, 10,
                Component.translatable("config.mcvoice.translate.appid"), font));
            y += 11;
            appIdBox = new EditBox(font, x, y, buttonWidth, 18,
                Component.translatable("config.mcvoice.translate.appid"));
            appIdBox.setMaxLength(64);
            appIdBox.setValue(ModConfig.get().baiduAppId);
            appIdBox.setResponder(text -> {
                ModConfig.get().baiduAppId = text.trim();
                ModConfig.save();
            });
            addRenderableWidget(appIdBox);
            y += ROW_STEP;

            addRenderableWidget(new StringWidget(x, y, buttonWidth, 10,
                Component.translatable("config.mcvoice.translate.key"), font));
            y += 11;
            keyBox = new EditBox(font, x, y, buttonWidth, 18,
                Component.translatable("config.mcvoice.translate.key"));
            keyBox.setMaxLength(128);
            keyBox.setValue(ModConfig.get().baiduKey);
            keyBox.setResponder(text -> {
                ModConfig.get().baiduKey = text.trim();
                ModConfig.save();
            });
            addRenderableWidget(keyBox);
            y += ROW_STEP;
        }
        y += 2;

        Component hintText = Component.translatable("config.mcvoice.translate.hint");
        MultiLineTextWidget hint = new MultiLineTextWidget(hintText, font);
        hint.setX(x);
        hint.setY(y);
        hint.setMaxWidth(buttonWidth);
        hint.setMaxRows(MAX_NOTE_ROWS);
        hint.setCentered(false);
        addRenderableWidget(hint);

        int contentBottomY = (y + scrollY) + font.wordWrapHeight(hintText, buttonWidth) + 8;
        int availableHeight = Math.max(80, height - BOTTOM_RESERVE);
        maxScrollY = Math.max(0, contentBottomY - availableHeight);
        int oldScroll = scrollY;
        scrollY = Math.max(0, Math.min(scrollY, maxScrollY));
        if (scrollY != oldScroll) {
            rebuildWidgets();
            return;
        }

        addRenderableWidget(Button.builder(Component.translatable("gui.mcvoice.back"),
                button -> ScreenUtil.setScreen(parent))
            .pos(centerX - 50, height - 32)
            .size(100, 20)
            .build());
    }

    private static Component enableLabel() {
        return Component.translatable("config.mcvoice.translate.enable",
            Component.translatable(ModConfig.get().translateEnabled ? "gui.mcvoice.on" : "gui.mcvoice.off"));
    }

    private static Component targetLabel() {
        TranslateLang.Lang lang = TranslateLang.byCode(ModConfig.get().translateTarget);
        return Component.translatable("config.mcvoice.translate.target",
            Component.translatable("config.mcvoice.translate.lang." + lang.keySuffix()));
    }

    private static Component providerLabel() {
        boolean baidu = "baidu".equalsIgnoreCase(ModConfig.get().translateProvider);
        return Component.translatable("config.mcvoice.translate.provider",
            Component.translatable("config.mcvoice.translate.provider." + (baidu ? "baidu" : "bing")));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int oldScroll = scrollY;
        scrollY = Math.max(0, Math.min(maxScrollY, scrollY - (int) Math.round(verticalAmount * 18)));
        if (scrollY != oldScroll) {
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xAA101018);
        super.extractRenderState(context, mouseX, mouseY, delta);
        drawScrollBar(context);
    }

    private void drawScrollBar(GuiGraphicsExtractor context) {
        if (maxScrollY <= 0) {
            return;
        }
        int barX = width - 8;
        int trackTop = LIST_TOP;
        int trackBottom = height - 44;
        int trackHeight = trackBottom - trackTop;
        if (trackHeight < 24) {
            return;
        }
        int contentHeight = maxScrollY + trackHeight;
        float fraction = Math.min(1.0f, (float) scrollY / maxScrollY);
        int thumbHeight = Math.max(16, (int) (trackHeight * ((float) trackHeight / contentHeight)));
        if (thumbHeight > trackHeight) {
            thumbHeight = trackHeight;
        }
        int thumbY = trackTop + (int) ((trackHeight - thumbHeight) * fraction);
        context.fill(barX, trackTop, barX + 3, trackBottom, 0x40000000);
        context.fill(barX, thumbY, barX + 3, thumbY + thumbHeight, 0xC0FFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
