package io.github.as9pa.packview.gui;

import io.github.as9pa.packview.mixin.TextureManagerAccessor;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

/** Client thread only. */
public final class Textures {
    private Textures() {}

    /**
     * Deletes a texture made with getDynamicTextureLocation for good. Vanilla's deleteTexture keeps the texture object
     * registered, and a DynamicTexture holds all its pixels on the heap, so each one would stay until the game exits.
     */
    public static void free(TextureManager manager, ResourceLocation location) {
        manager.deleteTexture(location);   // looks the texture up, so before it is forgotten
        ((TextureManagerAccessor) manager).packview$textures().remove(location);
    }
}
