package afkanchors.mixin;

import net.minecraft.world.entity.decoration.Mannequin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The mannequin's own setters are private; the sitting statue needs no description and must not move. */
@Mixin(Mannequin.class)
public interface MannequinAccessor {
    @Invoker("setHideDescription")
    void afkanchors$setHideDescription(boolean hide);

    @Invoker("setImmovable")
    void afkanchors$setImmovable(boolean immovable);
}
