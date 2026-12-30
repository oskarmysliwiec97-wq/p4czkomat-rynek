package pl.p4czkomat.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface ScreenAccessor {
    @Accessor("x") int p4_x();
    @Accessor("y") int p4_y();
}
