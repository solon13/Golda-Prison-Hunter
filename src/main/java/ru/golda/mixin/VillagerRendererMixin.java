package ru.golda.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Assigns the supplied 64x64 player-skin textures to the named NPC villagers.
 * The current NPC entities remain villagers; this changes their texture selection.
 */
@Mixin(VillagerRenderer.class)
public abstract class VillagerRendererMixin {
    @Inject(method = "getTextureLocation", at = @At("HEAD"), cancellable = true)
    private void golda$useNpcSkin(VillagerRenderState state, CallbackInfoReturnable<Identifier> cir) {
        if (state.nameTag == null) return;
        String name = state.nameTag.getString();
        String texture = switch (name) {
            case "Навальный" -> "navalny";
            case "Алексей Навальный (зелёнка)" -> "navalny_green";
            case "коч братан" -> "koch_brat";
            case "Старик-охранник 1", "Старик-охранник 2", "Старик-охранник 3",
                 "Охранник на посту" -> "ded_veteran";
            default -> null;
        };
        if (texture != null) {
            cir.setReturnValue(Identifier.parse("golda_prison_hunter:textures/entity/" + texture + ".png"));
        }
    }
}
