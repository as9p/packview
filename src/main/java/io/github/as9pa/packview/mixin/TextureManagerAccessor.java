package io.github.as9pa.packview.mixin;

import java.util.Map;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The textures by location, so a deleted one can be forgotten: vanilla's deleteTexture only frees the GL texture. */
@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
    @Accessor("mapTextureObjects")
    Map<ResourceLocation, ITextureObject> packview$textures();
}
