package com.example.daredevil;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class DaredevilClient implements ClientModInitializer {
    public static final double RADIUS = 50.0;
    private static boolean enabled = false;
    private static KeyBinding toggleKey;
    private static Vec3d lastMovePulsePos = null;
    private static int moveCooldownTicks = 0;

    private static final List<SoundPulse> soundPulses = new ArrayList<>();
    private static final List<LayoutPulse> layoutPulses = new ArrayList<>();

    private record SoundPulse(Vec3d origin, long createdTick, int maxAgeTicks, boolean nearMob) {}
    private record LayoutPulse(Vec3d origin, long createdTick, int maxAgeTicks, List<BlockPos> contours) {}

    public static boolean isEnabled() { return enabled; }

    public static void registerSoundPulse(Vec3d pos, SoundCategory category) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        double dist = client.player.getPos().distanceTo(pos);
        if (dist > RADIUS || dist < 0.5) return;
        Box box = new Box(pos.add(-2.5, -2.5, -2.5), pos.add(2.5, 2.5, 2.5));
        boolean nearMob = !client.world.getEntitiesByClass(MobEntity.class, box, e -> true).isEmpty();
        if (!nearMob && category != SoundCategory.HOSTILE && category != SoundCategory.NEUTRAL) return;
        soundPulses.add(new SoundPulse(pos, client.world.getTime(), 45, nearMob));
    }

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.daredevil_sense.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.daredevil_sense"));
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        HudRenderCallback.EVENT.register(this::onHudRender);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(this::onWorldRender);
    }

    private void onClientTick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            soundPulses.clear();
            layoutPulses.clear();
            if (client.player != null) {
                lastMovePulsePos = client.player.getPos();
                if (enabled) triggerLayoutPulse(client);
            }
        }
        if (!enabled || client.player == null || client.world == null) return;
        if (moveCooldownTicks > 0) moveCooldownTicks--;
        Vec3d cur = client.player.getPos();
        if (lastMovePulsePos == null) lastMovePulsePos = cur;
        else if (cur.distanceTo(lastMovePulsePos) >= 2.25 && moveCooldownTicks == 0) {
            triggerLayoutPulse(client);
            lastMovePulsePos = cur;
            moveCooldownTicks = 14;
        }
        long tick = client.world.getTime();
        soundPulses.removeIf(p -> tick - p.createdTick() > p.maxAgeTicks());
        layoutPulses.removeIf(p -> tick - p.createdTick() > p.maxAgeTicks());
    }

    private void triggerLayoutPulse(MinecraftClient client) {
        if (client.world == null || client.player == null) return;
        BlockPos center = client.player.getBlockPos();
        List<BlockPos> contours = new ArrayList<>();
        BlockPos.Mutable c = new BlockPos.Mutable();
        for (int dx = -18; dx <= 18; dx += 2) {
            for (int dy = -6; dy <= 6; dy += 2) {
                for (int dz = -18; dz <= 18; dz += 2) {
                    c.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (c.getSquaredDistance(center) > RADIUS * RADIUS) continue;
                    BlockState st = client.world.getBlockState(c);
                    if (!st.isAir() && st.isFullCube(client.world, c)) contours.add(c.toImmutable());
                }
            }
        }
        layoutPulses.add(new LayoutPulse(client.player.getPos(), client.world.getTime(), 35, contours));
    }

    private void onHudRender(DrawContext context, float tickDelta) {
        if (!enabled) return;
        MinecraftClient client = MinecraftClient.getInstance();
        context.fill(0, 0, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight(), 0xF205070C);
    }

    private void onWorldRender(WorldRenderContext ctx) {
        if (!enabled) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        MatrixStack matrices = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        long tick = client.world.getTime();
        float partial = ctx.tickDelta();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(2.0f);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = matrices.peek().getPositionMatrix();
        buf.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);

        for (LayoutPulse p : layoutPulses) {
            float progress = (tick - p.createdTick() + partial) / p.maxAgeTicks();
            int a = (int) (Math.max(0f, 1f - progress) * 180);
            double waveR = progress * RADIUS;
            for (BlockPos pos : p.contours()) {
                if (Math.abs(Math.sqrt(pos.getSquaredDistance(p.origin())) - waveR) < 4.5) {
                    addBox(buf, mat, pos.getX(), pos.getY(), pos.getZ(), 1.0, 90, 220, 255, a);
                }
            }
        }

        Vec3d chest = client.player.getPos().add(0, 1.0, 0);
        for (SoundPulse p : soundPulses) {
            float progress = (tick - p.createdTick() + partial) / p.maxAgeTicks();
            int a = (int) (Math.max(0f, 1f - progress) * 235);
            Vec3d o = p.origin();
            addBox(buf, mat, o.x - 0.45, o.y, o.z - 0.45, 0.9, 255, 85, 65, a);
            Vec3d tr = o.lerp(chest, Math.min(1.0, progress * 1.35));
            line(buf, mat, (float) o.x, (float) (o.y + 0.5), (float) o.z, (float) tr.x, (float) (tr.y + 0.5), (float) tr.z, 255, 90, 55, a);
        }

        tess.draw();
        matrices.pop();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void addBox(BufferBuilder b, Matrix4f m, double x, double y, double z, double s, int r, int g, int bl, int a) {
        float x0 = (float) x, y0 = (float) y, z0 = (float) z, x1 = (float) (x + s), y1 = (float) (y + s), z1 = (float) (z + s);
        line(b, m, x0, y0, z0, x1, y0, z0, r, g, bl, a); line(b, m, x1, y0, z0, x1, y0, z1, r, g, bl, a);
        line(b, m, x1, y0, z1, x0, y0, z1, r, g, bl, a); line(b, m, x0, y0, z1, x0, y0, z0, r, g, bl, a);
        line(b, m, x0, y1, z0, x1, y1, z0, r, g, bl, a); line(b, m, x1, y1, z0, x1, y1, z1, r, g, bl, a);
        line(b, m, x1, y1, z1, x0, y1, z1, r, g, bl, a); line(b, m, x0, y1, z1, x0, y1, z0, r, g, bl, a);
        line(b, m, x0, y0, z0, x0, y1, z0, r, g, bl, a); line(b, m, x1, y0, z0, x1, y1, z0, r, g, bl, a);
        line(b, m, x1, y0, z1, x1, y1, z1, r, g, bl, a); line(b, m, x0, y0, z1, x0, y1, z1, r, g, bl, a);
    }

    private static void line(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int r, int g, int bl, int a) {
        b.vertex(m, x0, y0, z0).color(r, g, bl, a).next();
        b.vertex(m, x1, y1, z1).color(r, g, bl, a).next();
    }
}
