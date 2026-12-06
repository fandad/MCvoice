package com.mcvoice.ttvoice.screen;

import com.mcvoice.ttvoice.ModConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class AdvancedConfigScreen extends Screen {
    private final Screen parent;
    private EditBox commandBox;
    private int scrollY;
    private int maxScrollY;

    public AdvancedConfigScreen(Screen parent) {
        super(Component.translatable("config.mcvoice.advanced"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int buttonWidth = Math.min(360, width - 40);
        int x = centerX - buttonWidth / 2;
        int y = 38 - scrollY;

        addRenderableWidget(new StringWidget(centerX - buttonWidth / 2, 14 - scrollY, buttonWidth, 20,
            Component.translatable("config.mcvoice.advanced"), font));

        AbstractSliderButton volumeSlider = new AbstractSliderButton(
            x, y, buttonWidth, 30,
            Component.translatable("config.mcvoice.volume.label", Math.round(ModConfig.get().volume * 100)),
            Math.max(0.0, Math.min(1.0, ModConfig.get().volume / 2.0))
        ) {
            @Override
            protected void updateMessage() {
                setMessage(Component.translatable("config.mcvoice.volume.label", Math.round(value * 200)));
            }

            @Override
            protected void applyValue() {
                ModConfig.get().volume = (float) Math.round(value * 200) / 100.0f;
                ModConfig.save();
            }
        };
        volumeSlider.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.volume.tooltip")));
        addRenderableWidget(volumeSlider);
        y += 34;

        AbstractSliderButton distanceSlider = new AbstractSliderButton(
            x, y, buttonWidth, 20,
            Component.translatable("config.mcvoice.distance.label", Math.round(ModConfig.get().distance)),
            Math.max(0.0, Math.min(1.0, (ModConfig.get().distance - 1.0) / 127.0))
        ) {
            @Override
            protected void updateMessage() {
                setMessage(Component.translatable("config.mcvoice.distance.label", Math.round(1 + value * 127)));
            }

            @Override
            protected void applyValue() {
                ModConfig.get().distance = 1.0f + (float) Math.round(value * 127);
                ModConfig.save();
            }
        };
        distanceSlider.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.distance.tooltip")));
        addRenderableWidget(distanceSlider);
        y += 24;

        Checkbox externalCheckbox = Checkbox.builder(
                Component.translatable("config.mcvoice.external.command.enable"), font)
            .selected(ModConfig.get().externalTts)
            .pos(x, y)
            .onValueChange((checkbox, selected) -> {
                ModConfig.get().externalTts = selected;
                if (selected) {
                    ModConfig.get().externalServiceTts = false;
                }
                ModConfig.save();
                commandBox.setEditable(selected);
            })
            .build();
        externalCheckbox.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.external.command.tooltip")));
        addRenderableWidget(externalCheckbox);
        y += 24;

        addRenderableWidget(new StringWidget(x, y, buttonWidth, 10,
            Component.translatable("config.mcvoice.external.command.label"), font));
        y += 11;
        commandBox = new EditBox(font, x, y, buttonWidth, 20,
            Component.translatable("config.mcvoice.external.command.hint"));
        commandBox.setMaxLength(2000);
        commandBox.setValue(ModConfig.get().externalCommand);
        commandBox.setEditable(ModConfig.get().externalTts);
        commandBox.setResponder(text -> {
            ModConfig.get().externalCommand = text;
            ModConfig.save();
        });
        commandBox.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.external.command.tooltip")));
        addRenderableWidget(commandBox);
        y += 31;

        Button serviceButton = Button.builder(
                Component.translatable("config.mcvoice.external.service.open"),
                button -> ScreenUtil.setScreen(new ExternalTtsServiceScreen(this)))
            .pos(x, y)
            .size(buttonWidth, 20)
            .build();
        serviceButton.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.external.service.tooltip")));
        addRenderableWidget(serviceButton);

        Button audioOutputButton = Button.builder(
                Component.translatable("config.mcvoice.audioout.open"),
                button -> ScreenUtil.setScreen(new AudioOutputScreen(this)))
            .pos(x, y + 24)
            .size(buttonWidth, 20)
            .build();
        audioOutputButton.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.audioout.tooltip")));
        addRenderableWidget(audioOutputButton);

        Button translateButton = Button.builder(
                Component.translatable("config.mcvoice.translate.open"),
                button -> ScreenUtil.setScreen(new TranslateScreen(this)))
            .pos(x, y + 48)
            .size(buttonWidth, 20)
            .build();
        translateButton.setTooltip(Tooltip.create(Component.translatable("config.mcvoice.translate.tooltip")));
        addRenderableWidget(translateButton);

        MultiLineTextWidget explanation = new MultiLineTextWidget(
            Component.translatable("config.mcvoice.external.command.explain"), font);
        explanation.setX(x);
        explanation.setY(y + 72);
        explanation.setMaxWidth(buttonWidth);
        explanation.setMaxRows(4);
        explanation.setCentered(false);
        addRenderableWidget(explanation);

        int availableHeight = Math.max(80, height - 66);
        maxScrollY = Math.max(0, (y + 158) - availableHeight);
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
        int trackTop = 10;
        int trackBottom = height - 40;
        int trackHeight = trackBottom - trackTop;
        if (trackHeight < 24) {
            return;
        }
        int contentHeight = maxScrollY + trackHeight;
        float fraction = Math.min(1.0f, (float) scrollY / maxScrollY);
        int thumbHeight = Math.max(16,
            (int) (trackHeight * ((float) trackHeight / contentHeight)));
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
