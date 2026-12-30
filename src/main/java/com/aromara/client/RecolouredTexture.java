package com.aromara.client;

import com.aromara.Aromara;
import com.aromara.client.Recolour.Wave;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.Reader;
import java.util.List;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/** Rebuilds the research background from the active resource pack on each reload. */
final class RecolouredTexture extends SimpleTexture {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation ID = Aromara.id("textures/gui/research_back.png");
    private static final ResourceLocation PLAN = Aromara.id("recolour/gui/research_back.json");

    private RecolouredTexture() {
        super(ID);
    }

    static void register(TextureManager textures) {
        textures.register(ID, new RecolouredTexture());
    }

    @Override
    protected TextureImage getTextureImage(ResourceManager manager) {
        if (manager.getResource(ID).isPresent()) return super.getTextureImage(manager);   // drawn by a resource pack
        try {
            Plan plan = Plan.load(manager);
            TextureImage donor = TextureImage.load(manager, plan.source);
            plan.apply(donor.getImage());
            return donor;
        } catch (IOException | JsonParseException e) {
            LOG.warn("Could not recolour {}", ID, e);
            NativeImage missing = new NativeImage(16, 16, false);   // an error here would drop this texture until a restart
            missing.fillRect(0, 0, 16, 16, 0xFFF800F8);
            return new TextureImage(null, missing);
        }
    }

    /** The image's pixels as ARGB rows; 1.21.1 keeps them as ABGR. */
    private static int[] read(NativeImage image) {
        int[] px = image.getPixelsRGBA();
        for (int i = 0; i < px.length; i++) px[i] = swapRedBlue(px[i]);
        return px;
    }

    private static void write(NativeImage image, int[] px) {
        int w = image.getWidth();
        for (int i = 0; i < px.length; i++) image.setPixelRGBA(i % w, i / w, swapRedBlue(px[i]));
    }

    private static int swapRedBlue(int c) {
        return c & 0xFF00FF00 | c >> 16 & 0xFF | (c & 0xFF) << 16;
    }

    private record Plan(ResourceLocation source, double meanHue, double drift, List<Wave> waves) {
        private static final Codec<Wave> WAVE = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Wave::x),
                Codec.INT.fieldOf("y").forGetter(Wave::y),
                Codec.DOUBLE.fieldOf("weight").forGetter(Wave::weight),
                Codec.DOUBLE.fieldOf("phase").forGetter(Wave::phase)
        ).apply(i, Wave::new));

        private static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("source").forGetter(Plan::source),
                Codec.doubleRange(0, 1).fieldOf("mean_hue").forGetter(Plan::meanHue),
                Codec.doubleRange(0, 1).optionalFieldOf("drift", 0.0).forGetter(Plan::drift),
                WAVE.listOf(0, 64).optionalFieldOf("waves", List.of()).forGetter(Plan::waves)
        ).apply(i, Plan::new));

        static Plan load(ResourceManager manager) throws IOException {
            try (Reader in = manager.openAsReader(PLAN)) {
                return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(in)).getOrThrow(m -> new IOException(PLAN + ": " + m));
            }
        }

        void apply(NativeImage image) {
            int[] px = read(image);
            Recolour.turnHue(px, image.getWidth(), meanHue, drift, waves);
            write(image, px);
        }
    }
}
