package fr.hugman.mubble.platformer.client.camera;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.hugman.mubble.Mubble;
import fr.hugman.mubble.platformer.client.PlatformerClientConfig;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;

/**
 * The player showing through what hides them from the orbit camera, in a light gray.
 * <p>
 * The model is drawn twice more where something is in front of it: first among the solid models,
 * before any entity, marking in the alpha where the world hides the player; then among the
 * translucent ones, tinting only the marked pixels. Drawn in one go, the skin layers, armor and
 * held items, a hair in front of the body, would show the body through them.
 */
@Environment(EnvType.CLIENT)
public final class PlatformerSilhouette {
    private static final int OPACITY = 120;
    /** The depth buffer is reversed: nearer is greater. */
    private static final DepthStencilState BEHIND = new DepthStencilState(CompareOp.LESS_THAN, false);
    public static final RenderPipeline MARK_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Mubble.id("pipeline/platformer_silhouette_mark"))
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALPHA))
            .withDepthStencilState(BEHIND)
            .withCull(true)
            .build());
    /**
     * An alpha of 1, where the first pass did not mark, leaves the pixel as it is. The alpha goes
     * back to 1, so a pixel is only tinted once.
     */
    public static final RenderPipeline TINT_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Mubble.id("pipeline/platformer_silhouette_tint"))
            .withColorTargetState(new ColorTargetState(new BlendFunction(BlendFactor.ONE_MINUS_DST_ALPHA, BlendFactor.DST_ALPHA, BlendFactor.ONE, BlendFactor.ZERO)))
            .withDepthStencilState(BEHIND)
            .withCull(true)
            .build());
    public static final RenderType MARK = RenderType.create("mubble_platformer_silhouette_mark", RenderSetup.builder(MARK_PIPELINE).createRenderSetup());
    public static final RenderType TINT = RenderType.create("mubble_platformer_silhouette_tint", RenderSetup.builder(TINT_PIPELINE).createRenderSetup());
    private static final int MARK_COLOR = ARGB.color(255 - OPACITY, 255, 255, 255);
    private static final int TINT_COLOR = ARGB.color(255, 190, 190, 190);
    public static final RenderStateDataKey<Boolean> SHOWN = RenderStateDataKey.create(() -> "Mubble platformer silhouette");
    /** Before the entities, so that the mark only sees the world. */
    private static final int ORDER = -1;

    private PlatformerSilhouette() {
    }

    public static void init() {
    }

    public static boolean shown(Entity entity) {
        return entity == Minecraft.getInstance().player && !entity.isInvisible() && PlatformerClientConfig.get().silhouette() && PlatformerCamera.isOrbiting();
    }

    public static <S extends LivingEntityRenderState> void submit(Model<? super S> model, S state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (Boolean.TRUE.equals(state.getData(SHOWN))) {
            var submits = collector.order(ORDER);
            submits.submitModel(model, state, poseStack, MARK, state.lightCoords, OverlayTexture.NO_OVERLAY, MARK_COLOR, null, 0, null);
            submits.submitModel(model, state, poseStack, TINT, state.lightCoords, OverlayTexture.NO_OVERLAY, TINT_COLOR, null, 0, null);
        }
    }
}
