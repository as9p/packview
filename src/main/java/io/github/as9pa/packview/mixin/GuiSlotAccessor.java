package io.github.as9pa.packview.mixin;

import net.minecraft.client.gui.GuiSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the packs screen end a list's own drag. */
@Mixin(GuiSlot.class)
public interface GuiSlotAccessor {
    /** Where the list's scroll drag was last; -1 when there is none. */
    @Accessor("initialClickY")
    void packview$setInitialClickY(int y);
}
