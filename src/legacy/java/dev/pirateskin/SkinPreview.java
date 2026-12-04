package dev.pirateskin;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.PlayerSkin;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public record SkinPreview(PlayerSkin skin) {
    static CompletableFuture<Optional<SkinPreview>> load(Minecraft client, MinecraftSkins.Skin source) {
        var profile = new GameProfile(source.id(), source.name());
        profile.getProperties().put("textures", new Property("textures", source.textureProperty(), source.signature()));
        return client.getSkinManager().getOrLoad(profile).thenApply(result -> result.map(SkinPreview::new));
    }

    public PlayerSkin applyTo(PlayerSkin original) {
        return new PlayerSkin(skin.texture(), skin.textureUrl(), original.capeTexture(), original.elytraTexture(), skin.model(), false);
    }
}
