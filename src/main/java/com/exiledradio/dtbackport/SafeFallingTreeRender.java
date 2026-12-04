package com.exiledradio.dtbackport;

import com.ferreusveritas.dynamictrees.entities.EntityFallingTree;
import com.ferreusveritas.dynamictrees.models.ModelTrackerCacheEntityFallingTree;
import com.ferreusveritas.dynamictrees.render.RenderFallingTree;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Dynamic Trees' falling tree renderer, guarded. A felled tree is an entity that is saved with the world and drawn from
 * hundreds of blocks away (its box is the whole tree), so a tree that fails to draw crashes the client every time it
 * comes into view, on every load, until the entity is edited out of the world (a CurseForge report: felling a pale oak
 * at its awake creaking heart). Here a tree that fails to build or draw is logged once and not drawn again; the server
 * still ends its fall and drops its wood as usual.
 */
@SideOnly(Side.CLIENT)
final class SafeFallingTreeRender extends RenderFallingTree {

    private static final Set<EntityFallingTree> BROKEN = Collections.newSetFromMap(new WeakHashMap<>());
    private static Field isDrawing;

    private SafeFallingTreeRender(RenderManager manager) {
        super(manager);
    }

    /** In preInit, after Dynamic Trees' own (a later registration for the same class wins). */
    static void register() {
        RenderingRegistry.registerEntityRenderingHandler(EntityFallingTree.class, SafeFallingTreeRender::new);
    }

    @Override
    public void doRender(EntityFallingTree entity, double x, double y, double z, float entityYaw, float partialTicks) {
        if (BROKEN.contains(entity)) {
            return;
        }
        try {
            // Build the model first (where a bad tree fails), before any GL state is touched.
            if (entity.isClientBuilt() && entity.shouldRender()) {
                ModelTrackerCacheEntityFallingTree.getModel(entity);
            }
            super.doRender(entity, x, y, z, entityYaw, partialTicks);
        } catch (RuntimeException | LinkageError e) {
            BROKEN.add(entity);
            ModelTrackerCacheEntityFallingTree.modelMap.remove(entity.getEntityId());
            endDrawing();
            DynamicTreesBackport.LOGGER.error("A felled tree could not be drawn and is hidden (species {}, cut at {}, {} branches).",
                    entity.getDestroyData().species, entity.getDestroyData().cutPos, entity.getDestroyData().getNumBranches(), e);
        }
    }

    /** Ends a draw the failure left open, so the next one does not fail with "Already building". */
    private static void endDrawing() {
        try {
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            if (isDrawing == null) {
                isDrawing = ReflectionHelper.findField(BufferBuilder.class, "isDrawing", "field_179010_r");
            }
            if (isDrawing.getBoolean(buffer)) {
                buffer.finishDrawing();
                buffer.reset();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            DynamicTreesBackport.LOGGER.warn("Could not end the felled tree's open draw.", e);
        }
    }
}
