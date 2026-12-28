package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class ExampleModClient implements ClientModInitializer {

    static final int[] COLORS = {
        0xFFFF69B4, 0xFF111111, 0xFF888888,
        0xFF3A7BFF, 0xFF9B59FF, 0xFF3DDBB0
    };
    static final String[] COLOR_NAMES = {
        "Розовый", "Чёрный", "Серый",
        "Синий", "Фиолетовый", "Мятный"
    };

    static int colorIndex = 0;
    static int hudAlpha = 170;
    static int radarRange = 50;
    static int swingMode = 0;
    static final String[] SWING_NAMES = {"Обычный", "Медленный", "Быстрый"};

    static boolean showTopBar = true;
    static boolean showArmor = true;
    static boolean showTarget = true;
    static boolean showRadar = true;
    static boolean showCoords = true;
    static boolean showEffects = true;
    static boolean showWaypoints = true;
    static boolean showCompass = true;
    static boolean showDirection = true;
    static boolean showDurability = true;
    static boolean showCombo = true;
    static boolean showClock = true;

    static boolean fullbright = false;
    static boolean smallFire = true;
    static boolean leftHand = false;

    static float handX = 0f, handY = 0f, handZ = 0f, handScale = 1.0f;

    static int armorX = 4, armorY = -1;
    static int targetX = -1, targetY = -1;
    static int infoX = 4, infoY = 22;
    static int effectX = -1, effectY = 22;

    static KeyMapping menuKey, swapKey, brightKey, markKey;

    static LivingEntity lastTarget;
    static long lastTargetTime;
    static int combo = 0;
    static long lastHitTime = 0;
    static final ArrayDeque<Long> clicks = new ArrayDeque<>();
    static boolean wasDown = false;

    static class Waypoint {
        String name;
        double x, y, z;
        Waypoint(String n, double x, double y, double z) {
            this.name = n; this.x = x; this.y = y; this.z = z;
        }
    }
    static final List<Waypoint> waypoints = new ArrayList<>();
    static String pendingName = "Метка";

    static int accent() { return COLORS[colorIndex]; }
    static int bg() { return hudAlpha << 24; }

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.lumin.menu", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));
        swapKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.lumin.swap", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, KeyMapping.Category.MISC));
        brightKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.lumin.bright", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, KeyMapping.Category.MISC));
        markKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.lumin.mark", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);

        HudElementRegistry.attachElementAfter(
            VanillaHudElements.HOTBAR,
            Identifier.fromNamespaceAndPath("lumin", "hud"),
            this::renderHud);
    }

    void onTick(Minecraft mc) {
        if (mc.player == null) return;
        trackClicks(mc);

        while (menuKey.consumeClick()) mc.setScreen(new LuminScreen());
        while (brightKey.consumeClick()) fullbright = !fullbright;
        while (markKey.consumeClick()) {
            waypoints.add(new Waypoint("Метка " + (waypoints.size() + 1),
                mc.player.getX(), mc.player.getY(), mc.player.getZ()));
        }
        while (swapKey.consumeClick()) {
            int cur = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot((cur + 1) % 9);
        }

        if (fullbright) {
            mc.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.NIGHT_VISION, 400, 0, false, false));
        }

        if (mc.hitResult != null
            && mc.hitResult.getType() == HitResult.Type.ENTITY
            && mc.options.keyAttack.isDown()) {
            Object e = ((EntityHitResult) mc.hitResult).getEntity();
            if (e instanceof LivingEntity le) {
                lastTarget = le;
                lastTargetTime = System.currentTimeMillis();
            }
        }

        if (lastTarget != null && lastTarget.hurtTime > 0
            && System.currentTimeMillis() - lastHitTime > 400) {
            combo++;
            lastHitTime = System.currentTimeMillis();
        }
        if (System.currentTimeMillis() - lastHitTime > 3000) combo = 0;
    }

    static void trackClicks(Minecraft mc) {
        boolean down = mc.options.keyAttack.isDown();
        long now = System.currentTimeMillis();
        if (down && !wasDown) clicks.add(now);
        wasDown = down;
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000) clicks.poll();
    }

    void renderHud(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        if (mc.screen instanceof LuminScreen) return;
        drawAll(g, mc);
    }

    static void drawAll(GuiGraphics g, Minecraft mc) {
        drawTopBar(g, mc);
        if (showCoords) drawInfo(g, mc);
        if (showArmor) drawArmor(g, mc);
        if (showTarget) drawTarget(g, mc);
        if (showEffects) drawEffects(g, mc);
        if (showWaypoints) drawWaypoints(g, mc);
        if (showCompass) drawCompass(g, mc);
        if (showCombo && combo > 1) drawCombo(g, mc);
        if (showRadar && canUseRadar(mc)) drawRadar(g, mc);
    }

    static void drawTopBar(GuiGraphics g, Minecraft mc) {
        int w = g.guiWidth();
        g.fill(0, 0, w, 16, bg());
        g.fill(2, 2, 14, 14, accent());
        g.drawString(mc.font, "L", 6, 4, 0xFFFFFFFF, true);
        g.drawString(mc.font, "Lumin", 18, 4, accent(), true);
        String right = mc.getFps() + " FPS   " + clicks.size() + " CPS";
        if (showClock) {
            java.time.LocalTime t = java.time.LocalTime.now();
            right = String.format("%02d:%02d   ", t.getHour(), t.getMinute()) + right;
        }
        g.drawString(mc.font, right, w - mc.font.width(right) - 4, 4, 0xFFFFFFFF, true);
    }

    static void drawInfo(GuiGraphics g, Minecraft mc) {
        int y = infoY;
        String c = (int) mc.player.getX() + " " + (int) mc.player.getY()
            + " " + (int) mc.player.getZ();
        g.drawString(mc.font, c, infoX, y, 0xFFFFFFFF, true);
        y += 11;
        if (showDirection) {
            g.drawString(mc.font, mc.player.getDirection().getName(),
                infoX, y, accent(), true);
        }
    }

    static void drawArmor(GuiGraphics g, Minecraft mc) {
        EquipmentSlot[] slots = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET
        };
        int x = armorX;
        int y = armorY < 0 ? g.guiHeight() / 2 - 40 : armorY;
        for (EquipmentSlot s : slots) {
            ItemStack st = mc.player.getItemBySlot(s);
            if (!st.isEmpty()) {
                g.renderItem(st, x, y);
                if (showDurability && st.isDamageableItem()) {
                    int left = st.getMaxDamage() - st.getDamageValue();
                    int pct = left * 100 / st.getMaxDamage();
                    g.drawString(mc.font, pct + "%", x + 20, y + 4, 0xFFFFFFFF, true);
                }
            }
            y += 20;
        }
    }

    static void drawTarget(GuiGraphics g, Minecraft mc) {
        boolean editing = mc.screen instanceof LuminScreen;
        if (!editing) {
            if (lastTarget == null) return;
            if (System.currentTimeMillis() - lastTargetTime > 4000) return;
            if (!lastTarget.isAlive()) return;
        }
        int w = 120;
        int x = targetX < 0 ? g.guiWidth() / 2 - w / 2 : targetX;
        int y = targetY < 0 ? g.guiHeight() / 2 + 40 : targetY;

        float hp = lastTarget != null ? lastTarget.getHealth() : 20f;
        float max = lastTarget != null ? lastTarget.getMaxHealth() : 20f;
        float ratio = Math.max(0f, Math.min(1f, hp / max));
        Component name = lastTarget != null ? lastTarget.getName() : Component.literal("Цель");

        g.fill(x - 2, y - 2, x + w + 2, y + 30, bg());
        g.drawString(mc.font, name, x, y, 0xFFFFFFFF, true);
        g.fill(x, y + 12, x + w, y + 18, 0xFF333333);
        g.fill(x, y + 12, x + (int) (w * ratio), y + 18, accent());
        g.drawString(mc.font, String.format("%.1f / %.1f", hp, max),
            x, y + 20, 0xFFCCCCCC, true);
    }

    static void drawEffects(GuiGraphics g, Minecraft mc) {
        int x = effectX < 0 ? g.guiWidth() - 110 : effectX;
        int y = effectY;
        for (var eff : mc.player.getActiveEffects()) {
            int sec = eff.getDuration() / 20;
            String name = eff.getEffect().value().getDisplayName().getString();
            String time = (sec / 60) + ":" + String.format("%02d", sec % 60);
            g.fill(x - 3, y - 2, x + 106, y + 10, bg());
            g.fill(x - 3, y - 2, x - 1, y + 10, accent());
            g.drawString(mc.font, name, x + 2, y, 0xFFFFFFFF, true);
            g.drawString(mc.font, time, x + 106 - mc.font.width(time) - 3, y, accent(), true);
            y += 14;
        }
    }

    static void drawWaypoints(GuiGraphics g, Minecraft mc) {
        int y = 70;
        for (Waypoint w : waypoints) {
            double dx = w.x - mc.player.getX();
            double dz = w.z - mc.player.getZ();
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            double angle = Math.atan2(dz, dx) - Math.toRadians(mc.player.getYRot() + 90.0);
            g.drawString(mc.font, arrowFor(angle) + " " + w.name + " " + dist + " м",
                4, y, accent(), true);
            y += 11;
        }
    }

    static String arrowFor(double angle) {
        double deg = Math.toDegrees(angle);
        deg = ((deg % 360) + 360) % 360;
        String[] arrows = {"→", "↘", "↓", "↙", "←", "↖", "↑", "↗"};
        return arrows[(int) Math.round(deg / 45.0) % 8];
    }

    static void drawCompass(GuiGraphics g, Minecraft mc) {
        float yaw = ((mc.player.getYRot() % 360) + 360) % 360;
        String[] dirs = {"Ю", "ЮЗ", "З", "СЗ", "С", "СВ", "В", "ЮВ"};
        String d = dirs[Math.round(yaw / 45f) % 8];
        int cx = g.guiWidth() / 2;
        g.fill(cx - 22, 20, cx + 22, 32, bg());
        g.drawCenteredString(mc.font, d + " " + (int) yaw, cx, 22, accent());
    }

    static void drawCombo(GuiGraphics g, Minecraft mc) {
        int cx = g.guiWidth() / 2;
        g.drawCenteredString(mc.font, "Комбо x" + combo, cx, g.guiHeight() / 2 - 30, accent());
    }

    static boolean canUseRadar(Minecraft mc) {
        return mc.hasSingleplayerServer() || mc.isLocalServer();
    }

    static void drawRadar(GuiGraphics g, Minecraft mc) {
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        float yaw = mc.player.getYRot();
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            double dx = p.getX() - mc.player.getX();
            double dz = p.getZ() - mc.player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > radarRange) continue;
            double angle = Math.atan2(dz, dx) - Math.toRadians(yaw + 90.0);
            int x = cx + (int) (Math.cos(angle) * 70);
            int y = cy + (int) (Math.sin(angle) * 70);
            g.fill(x - 3, y - 3, x + 3, y + 3, accent());
            g.drawString(mc.font, p.getName().getString() + " " + (int) dist + "m",
                x + 6, y - 4, 0xFFFFFFFF, true);
        }
    }

    static class LuminScreen extends Screen {
        int page = 0;
        String dragging = null;
        EditBox nameBox, xBox, yBox, zBox;

        LuminScreen() { super(Component.literal("Lumin Visuals")); }

        @Override
        protected void init() {
            clearWidgets();
            int cx = width / 2;
            int top = 22;
            addTab(cx - 175, top, 56, "Вид", 0);
            addTab(cx - 116, top, 56, "Рука", 1);
            addTab(cx - 57, top, 56, "Худы", 2);
            addTab(cx + 2, top, 56, "Метки", 3);
            addTab(cx + 61, top, 56, "Ещё", 4);
            int y = top + 30;
            if (page == 0) pageView(cx, y);
            if (page == 1) pageHand(cx, y);
            if (page == 2) pageHuds(cx, y);
            if (page == 3) pageMarks(cx, y);
            if (page == 4) pageMore(cx, y);
        }

        void addTab(int x, int y, int w, String label, int p) {
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                page = p;
                init();
            }).bounds(x, y, w, 20).build());
        }

        void addToggle(int x, int y, String label,
                       java.util.function.BooleanSupplier get,
                       java.util.function.Consumer<Boolean> set) {
            addRenderableWidget(Button.builder(
                Component.literal(label + ": " + onOff(get.getAsBoolean())), b -> {
                    set.accept(!get.getAsBoolean());
                    b.setMessage(Component.literal(label + ": " + onOff(get.getAsBoolean())));
                }).bounds(x, y, 160, 20).build());
        }

        void addStep(int x, int y, String label,
                     java.util.function.Supplier<String> get, Runnable step) {
            addRenderableWidget(Button.builder(
                Component.literal(label + ": " + get.get()), b -> {
                    step.run();
                    b.setMessage(Component.literal(label + ": " + get.get()));
                }).bounds(x, y, 160, 20).build());
        }

        static String onOff(boolean v) { return v ? "вкл" : "выкл"; }

        void pageView(int cx, int y) {
            addStep(cx - 80, y, "Цвет", () -> COLOR_NAMES[colorIndex],
                () -> colorIndex = (colorIndex + 1) % COLORS.length);
            addToggle(cx - 80, y + 26, "Полная яркость", () -> fullbright, v -> fullbright = v);
            addToggle(cx - 80, y + 52, "Маленький огонь", () -> smallFire, v -> smallFire = v);
            addStep(cx - 80, y + 78, "Прозрачность фона", () -> hudAlpha + "",
                () -> hudAlpha = hudAlpha >= 240 ? 40 : hudAlpha + 40);
        }

        void pageHand(int cx, int y) {
            addStep(cx - 80, y, "Взмах", () -> SWING_NAMES[swingMode],
                () -> swingMode = (swingMode + 1) % SWING_NAMES.length);
            addToggle(cx - 80, y + 26, "Левая рука", () -> leftHand, v -> leftHand = v);
            addStep(cx - 80, y + 52, "Сдвиг X", () -> String.format("%.1f", handX),
                () -> handX = handX >= 1f ? -1f : handX + 0.1f);
            addStep(cx - 80, y + 78, "Сдвиг Y", () -> String.format("%.1f", handY),
                () -> handY = handY >= 1f ? -1f : handY + 0.1f);
            addStep(cx - 80, y + 104, "Сдвиг Z", () -> String.format("%.1f", handZ),
                () -> handZ = handZ >= 1f ? -1f : handZ + 0.1f);
            addStep(cx - 80, y + 130, "Размер", () -> String.format("%.1f", handScale),
                () -> handScale = handScale >= 1.6f ? 0.4f : handScale + 0.2f);
        }

        void pageHuds(int cx, int y) {
            addToggle(cx - 165, y, "Броня", () -> showArmor, v -> showArmor = v);
            addToggle(cx + 5, y, "Цель", () -> showTarget, v -> showTarget = v);
            addToggle(cx - 165, y + 26, "Радар", () -> showRadar, v -> showRadar = v);
            addToggle(cx + 5, y + 26, "Координаты", () -> showCoords, v -> showCoords = v);
            addToggle(cx - 165, y + 52, "Эффекты", () -> showEffects, v -> showEffects = v);
            addToggle(cx + 5, y + 52, "Метки", () -> showWaypoints, v -> showWaypoints = v);
            addToggle(cx - 165, y + 78, "Компас", () -> showCompass, v -> showCompass = v);
            addToggle(cx + 5, y + 78, "Комбо", () -> showCombo, v -> showCombo = v);
            addToggle(cx - 165, y + 104, "Прочность", () -> showDurability, v -> showDurability = v);
            addToggle(cx + 5, y + 104, "Часы", () -> showClock, v -> showClock = v);
            addStep(cx - 80, y + 130, "Дальность радара", () -> radarRange + " м",
                () -> radarRange = radarRange >= 100 ? 20 : radarRange + 10);
        }

        void pageMarks(int cx, int y) {
            Minecraft mc = Minecraft.getInstance();
            nameBox = new EditBox(font, cx - 100, y, 200, 18, Component.literal("Подпись"));
            nameBox.setValue(pendingName);
            nameBox.setMaxLength(20);
            addRenderableWidget(nameBox);

            xBox = new EditBox(font, cx - 100, y + 24, 60, 18, Component.literal("X"));
            yBox = new EditBox(font, cx - 30, y + 24, 60, 18, Component.literal("Y"));
            zBox = new EditBox(font, cx + 40, y + 24, 60, 18, Component.literal("Z"));
            addRenderableWidget(xBox);
            addRenderableWidget(yBox);
            addRenderableWidget(zBox);

            addRenderableWidget(Button.builder(Component.literal("Поставить здесь"), b -> {
                pendingName = nameBox.getValue();
                waypoints.add(new Waypoint(pendingName,
                    mc.player.getX(), mc.player.getY(), mc.player.getZ()));
                init();
            }).bounds(cx - 100, y + 48, 200, 20).build());

            addRenderableWidget(Button.builder(Component.literal("Поставить по координатам"), b -> {
                try {
                    double x = Double.parseDouble(xBox.getValue());
                    double yy = Double.parseDouble(yBox.getValue());
                    double z = Double.parseDouble(zBox.getValue());
                    pendingName = nameBox.getValue();
                    waypoints.add(new Waypoint(pendingName, x, yy, z));
                    init();
                } catch (NumberFormatException ignored) { }
            }).bounds(cx - 100, y + 72, 200, 20).build());

            int ly = y + 100;
            for (int i = 0; i < waypoints.size() && i < 6; i++) {
                final int idx = i;
                addRenderableWidget(Button.builder(
                    Component.literal("Удалить: " + waypoints.get(i).name), b -> {
                        waypoints.remove(idx);
                        init();
                    }).bounds(cx - 100, ly, 200, 18).build());
                ly += 20;
            }
        }

        void pageMore(int cx, int y) {
            addRenderableWidget(Button.builder(Component.literal("Сбросить позиции худов"), b -> {
                armorX = 4; armorY = -1;
                targetX = -1; targetY = -1;
                infoX = 4; infoY = 22;
                effectX 
