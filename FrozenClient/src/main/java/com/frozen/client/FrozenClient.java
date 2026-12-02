package com.frozen.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Properties;
import java.util.Random;

/** Frozen Client: a legit, winter-themed PvP HUD. Display only, no gameplay changes. */
public class FrozenClient implements ClientModInitializer {
    static final int PANEL = 0x902A4A6B, PANEL_ON = 0xD0BFE9FF, TEXT = 0xFFE8F6FF, DARK = 0xFF16324F, ACCENT = 0xFF7FD4FF;

    static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of("frozenclient", "main"));
    static KeyBinding toggleKey, snowKey, perfKey, editKey;
    static boolean hudOn = true, snowOn = true;
    static final Deque<Long> leftClicks = new ArrayDeque<>(), rightClicks = new ArrayDeque<>();
    static boolean lastL, lastR;

    // ---- movable / resizable HUD elements ----
    static class Elem {
        final String id;
        int x = -1, y = -1;
        float scale = 1f;
        int w = 40, h = 20;
        Elem(String id) { this.id = id; }
        int sw() { return Math.round(w * scale); }
        int sh() { return Math.round(h * scale); }
    }
    static final Elem KEYS = new Elem("keys"), ARMOR = new Elem("armor"), INFO = new Elem("info"), POTIONS = new Elem("potions");
    static final Elem[] ALL = {KEYS, ARMOR, INFO, POTIONS};

    static final int FLAKES = 140;
    static final float[] SX = new float[FLAKES], SY = new float[FLAKES], SS = new float[FLAKES];
    static { Random r = new Random(42); for (int i = 0; i < FLAKES; i++) { SX[i] = r.nextFloat(); SY[i] = r.nextFloat(); SS[i] = r.nextFloat(); } }

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.frozenclient.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
        snowKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.frozenclient.snow", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        perfKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.frozenclient.perf", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        editKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.frozenclient.edit", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL, CATEGORY));

        loadLayout();

        ClientLifecycleEvents.CLIENT_STARTED.register(c -> {
            try {
                Path flag = FabricLoader.getInstance().getConfigDir().resolve("frozenclient_perf_applied");
                if (!Files.exists(flag)) { applyPerf(c); Files.writeString(flag, "1"); }
            } catch (Exception ignored) {}
        });

        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            while (perfKey.wasPressed()) {
                applyPerf(c);
                if (c.player != null) c.player.sendMessage(Text.literal("Frozen: FPS preset applied"), true);
            }
            while (toggleKey.wasPressed()) hudOn = !hudOn;
            while (snowKey.wasPressed()) snowOn = !snowOn;
            while (editKey.wasPressed()) { if (c.player != null && c.currentScreen == null) c.setScreen(new EditScreen()); }
            boolean l = c.options.attackKey.isPressed(), r = c.options.useKey.isPressed();
            long now = System.currentTimeMillis();
            if (l && !lastL) leftClicks.add(now);
            if (r && !lastR) rightClicks.add(now);
            lastL = l; lastR = r;
            prune(leftClicks, now); prune(rightClicks, now);
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> { if (hudOn) drawHud(ctx); });

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> { if (snowOn) drawSnow(ctx, s.width, s.height, 140, 0xCC); });
            }
        });
    }

    /** Vanilla settings tuned for high FPS in PvP. Only changes options you could set yourself. */
    static void applyPerf(MinecraftClient mc) {
        var o = mc.options;
        o.getCloudRenderMode().setValue(CloudRenderMode.OFF);
        o.getViewDistance().setValue(10);
        o.getSimulationDistance().setValue(6);
        o.getEntityDistanceScaling().setValue(0.75);
        o.getBiomeBlendRadius().setValue(1);
        o.getMipmapLevels().setValue(2);
        o.getEntityShadows().setValue(false);
        o.getEnableVsync().setValue(false);
        o.getMaxFps().setValue(260);
        o.write();
    }

    static void prune(Deque<Long> q, long now) { while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst(); }

    // ---- layout save/load ----
    static Path cfg() { return FabricLoader.getInstance().getConfigDir().resolve("frozenclient.properties"); }

    static void loadLayout() {
        try {
            Path p = cfg();
            if (!Files.exists(p)) return;
            Properties pr = new Properties();
            try (var in = Files.newInputStream(p)) { pr.load(in); }
            for (Elem e : ALL) {
                e.x = Integer.parseInt(pr.getProperty(e.id + ".x", "-1"));
                e.y = Integer.parseInt(pr.getProperty(e.id + ".y", "-1"));
                e.scale = Float.parseFloat(pr.getProperty(e.id + ".scale", "1"));
            }
        } catch (Exception ignored) {}
    }

    static void saveLayout() {
        try {
            Properties pr = new Properties();
            for (Elem e : ALL) {
                pr.setProperty(e.id + ".x", String.valueOf(e.x));
                pr.setProperty(e.id + ".y", String.valueOf(e.y));
                pr.setProperty(e.id + ".scale", String.valueOf(e.scale));
            }
            try (var out = Files.newOutputStream(cfg())) { pr.store(out, "Frozen Client HUD layout"); }
        } catch (Exception ignored) {}
    }

    // ---- drawing ----
    static void drawSnow(DrawContext ctx, int w, int h, int count, int alpha) {
        float t = (System.currentTimeMillis() % 1_000_000L) / 1000f;
        int color = (alpha << 24) | 0xFFFFFF;
        for (int i = 0; i < Math.min(count, FLAKES); i++) {
            float y = (SY[i] * h + t * (15 + SS[i] * 35)) % h;
            float x = SX[i] * w + (float) Math.sin(t * 0.8 + i) * 12;
            x = ((x % w) + w) % w;
            int size = SS[i] > 0.7f ? 3 : 2;
            ctx.fill((int) x, (int) y, (int) x + size, (int) y + size, color);
        }
    }

    static void key(DrawContext ctx, MinecraftClient mc, String label, int x, int y, int w, int h, boolean on) {
        ctx.fill(x, y, x + w, y + h, on ? PANEL_ON : PANEL);
        ctx.fill(x, y, x + w, y + 1, ACCENT);
        int tw = mc.textRenderer.getWidth(label);
        ctx.drawText(mc.textRenderer, label, x + (w - tw) / 2, y + (h - 8) / 2, on ? DARK : TEXT, false);
    }

    static void ensurePos(Elem e, int sw) {
        if (e.x >= 0 && e.y >= 0) return;
        switch (e.id) {
            case "keys" -> { e.x = 8; e.y = 8; }
            case "armor" -> { e.x = 8; e.y = 104; }
            case "info" -> { e.x = sw - 84; e.y = 8; }
            default -> { e.x = sw - 110; e.y = 52; }
        }
    }

    static void drawElem(DrawContext ctx, MinecraftClient mc, Elem e, boolean preview) {
        ensurePos(e, ctx.getScaledWindowWidth());
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate((float) e.x, (float) e.y);
        m.scale(e.scale, e.scale);
        switch (e.id) {
            case "keys" -> drawKeys(ctx, mc, e);
            case "armor" -> drawArmor(ctx, mc, e, preview);
            case "info" -> drawInfo(ctx, mc, e);
            default -> drawPotions(ctx, mc, e, preview);
        }
        m.popMatrix();
    }

    static void drawKeys(DrawContext ctx, MinecraftClient mc, Elem e) {
        var o = mc.options;
        key(ctx, mc, "W", 25, 0, 22, 22, o.forwardKey.isPressed());
        key(ctx, mc, "A", 0, 25, 22, 22, o.leftKey.isPressed());
        key(ctx, mc, "S", 25, 25, 22, 22, o.backKey.isPressed());
        key(ctx, mc, "D", 50, 25, 22, 22, o.rightKey.isPressed());
        key(ctx, mc, "LMB " + leftClicks.size(), 0, 50, 35, 20, o.attackKey.isPressed());
        key(ctx, mc, "RMB " + rightClicks.size(), 37, 50, 35, 20, o.useKey.isPressed());
        key(ctx, mc, "SPACE", 0, 72, 72, 16, o.jumpKey.isPressed());
        e.w = 72; e.h = 88;
    }

    static void drawArmor(DrawContext ctx, MinecraftClient mc, Elem e, boolean preview) {
        int ay = 0;
        boolean any = false;
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (EquipmentSlot s : slots) {
            ItemStack st = mc.player.getEquippedStack(s);
            if (st.isEmpty()) continue;
            any = true;
            ctx.fill(0, ay, 72, ay + 18, PANEL);
            ctx.drawItem(st, 1, ay + 1);
            String d = st.isDamageable() ? String.valueOf(st.getMaxDamage() - st.getDamage()) : "";
            ctx.drawText(mc.textRenderer, d, 22, ay + 5, TEXT, false);
            ay += 20;
        }
        if (!any && preview) {
            ctx.fill(0, 0, 72, 18, PANEL);
            ctx.drawText(mc.textRenderer, "ARMOR", 6, 5, TEXT, false);
            ay = 20;
        }
        e.w = 72; e.h = Math.max(ay - 2, 18);
    }

    static void drawInfo(DrawContext ctx, MinecraftClient mc, Elem e) {
        int ping = 0;
        if (mc.getNetworkHandler() != null) {
            PlayerListEntry pe = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (pe != null) ping = pe.getLatency();
        }
        String[] info = {"FPS  " + mc.getCurrentFps(), "PING " + ping + " ms", "CPS  " + leftClicks.size() + " | " + rightClicks.size()};
        ctx.fill(0, 0, 76, 4 + info.length * 11, PANEL);
        ctx.fill(0, 0, 76, 1, ACCENT);
        for (int i = 0; i < info.length; i++) ctx.drawText(mc.textRenderer, info[i], 5, 5 + i * 11, TEXT, false);
        e.w = 76; e.h = 4 + info.length * 11;
    }

    static void drawPotions(DrawContext ctx, MinecraftClient mc, Elem e, boolean preview) {
        int ey = 0, maxw = 60;
        boolean any = false;
        for (StatusEffectInstance eff : mc.player.getStatusEffects()) {
            any = true;
            int secs = eff.getDuration() / 20;
            String line = eff.getEffectType().value().getName().getString() + " " + (secs / 60) + ":" + String.format("%02d", secs % 60);
            int lw = mc.textRenderer.getWidth(line) + 10;
            ctx.fill(0, ey, lw, ey + 13, PANEL);
            ctx.drawText(mc.textRenderer, line, 5, ey + 3, TEXT, false);
            maxw = Math.max(maxw, lw);
            ey += 15;
        }
        if (!any && preview) {
            String line = "POTIONS 1:30";
            int lw = mc.textRenderer.getWidth(line) + 10;
            ctx.fill(0, 0, lw, 13, PANEL);
            ctx.drawText(mc.textRenderer, line, 5, 3, TEXT, false);
            maxw = Math.max(maxw, lw);
            ey = 15;
        }
        e.w = maxw; e.h = Math.max(ey - 2, 13);
    }

    static void drawHud(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        if (mc.currentScreen instanceof EditScreen) return;
        if (snowOn) drawSnow(ctx, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), 45, 0x88);
        drawHotbarGlint(ctx, mc);
        for (Elem e : ALL) drawElem(ctx, mc, e, false);
    }

    /** Cosmetic icy shimmer + sparkles over gear in the hotbar. */
    static void drawHotbarGlint(DrawContext ctx, MinecraftClient mc) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        int x0 = w / 2 - 91 + 3, y0 = h - 22 + 3;
        long ms = System.currentTimeMillis();
        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty() || !st.isDamageable()) continue;
            int sx = x0 + i * 20;
            int phase = (int) ((ms / 25 + i * 37) % 70);
            for (int row = 0; row < 16; row++) {
                int bx = phase - row - 16;
                int a = Math.max(0, bx), b = Math.min(16, bx + 3);
                if (b > a) ctx.fill(sx + a, y0 + row, sx + b, y0 + row + 1, 0x55DFF4FF);
            }
            if ((ms / 180 + i * 7) % 12 < 2) {
                int px = sx + 1 + (int) ((i * 5 + ms / 900) % 14), py = y0 + 1 + (int) ((i * 3 + ms / 700) % 14);
                ctx.fill(px, py, px + 1, py + 1, 0xFFFFFFFF);
                ctx.fill(px - 1, py, px, py + 1, 0x99BFE9FF);
                ctx.fill(px + 1, py, px + 2, py + 1, 0x99BFE9FF);
                ctx.fill(px, py - 1, px + 1, py, 0x99BFE9FF);
                ctx.fill(px, py + 1, px + 1, py + 2, 0x99BFE9FF);
            }
        }
    }

    // ---- HUD editor screen ----
    static class EditScreen extends Screen {
        Elem sel = null, drag = null;
        int offX, offY;
        boolean wasDown = false;

        EditScreen() { super(Text.literal("Edit HUD")); }

        @Override
        protected void init() {
            int cx = width / 2, y = height - 28;
            addDrawableChild(ButtonWidget.builder(Text.literal("Smaller"), b -> rescale(-0.1f)).dimensions(cx - 155, y, 75, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Bigger"), b -> rescale(0.1f)).dimensions(cx - 77, y, 75, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Reset"), b -> {
                for (Elem e : ALL) { e.x = -1; e.y = -1; e.scale = 1f; }
                sel = null;
            }).dimensions(cx + 1, y, 75, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close()).dimensions(cx + 79, y, 75, 20).build());
        }

        void rescale(float d) {
            for (Elem e : ALL) {
                if (sel == null || sel == e) e.scale = Math.max(0.5f, Math.min(2f, Math.round((e.scale + d) * 10f) / 10f));
            }
        }

        public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
            ctx.fill(0, 0, width, height, 0x88001020);
        }

        @Override
        public void render(DrawContext ctx, int mx, int my, float delta) {
            super.render(ctx, mx, my, delta);
            for (Elem e : ALL) ensurePos(e, width);

            long win = client.getWindow().getHandle();
            boolean down = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            if (down && !wasDown && my < height - 36) {
                drag = null;
                for (int i = ALL.length - 1; i >= 0; i--) {
                    Elem e = ALL[i];
                    if (mx >= e.x && mx <= e.x + e.sw() && my >= e.y && my <= e.y + e.sh()) {
                        drag = e; sel = e; offX = mx - e.x; offY = my - e.y;
                        break;
                    }
                }
                if (drag == null) sel = null;
            }
            if (down && drag != null) {
                drag.x = Math.max(0, Math.min(width - drag.sw(), mx - offX));
                drag.y = Math.max(0, Math.min(height - drag.sh(), my - offY));
            }
            if (!down) drag = null;
            wasDown = down;

            for (Elem e : ALL) {
                drawElem(ctx, client, e, true);
                int c = e == sel ? 0xFFFFFFFF : ACCENT;
                ctx.fill(e.x - 1, e.y - 1, e.x + e.sw() + 1, e.y, c);
                ctx.fill(e.x - 1, e.y + e.sh(), e.x + e.sw() + 1, e.y + e.sh() + 1, c);
                ctx.fill(e.x - 1, e.y, e.x, e.y + e.sh(), c);
                ctx.fill(e.x + e.sw(), e.y, e.x + e.sw() + 1, e.y + e.sh(), c);
            }
            String tip = "Drag panels to move. Click one, then Smaller/Bigger (none selected = all).";
            ctx.drawText(textRenderer, tip, (width - textRenderer.getWidth(tip)) / 2, height - 44, TEXT, true);
        }

        public void removed() { saveLayout(); }
    }
}
