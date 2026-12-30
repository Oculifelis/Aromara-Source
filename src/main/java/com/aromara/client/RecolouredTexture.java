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
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/** Rebuilds the research background from the active resource pack on each reload. */
final class RecolouredTexture extends SimpleTexture {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Identifier ID = Aromara.id("textures/gui/research_back.png");
    private static final Identifier PLAN = Aromara.id("recolour/gui/research_back.json");

    private RecolouredTexture() {
        super(ID);
    }

    static void register(TextureManager textures) {
        // The texture manager loads this instance on the initial reload and on pack changes.
        textures.register(ID, new RecolouredTexture());
    }

    @Override
    public TextureContents loadContents(ResourceManager manager) throws IOException {
        if (manager.getResource(ID).isPresent()) return super.loadContents(manager);   // drawn by a resource pack
        try {
            Plan plan = Plan.load(manager);
            TextureContents donor = TextureContents.load(manager, plan.source);
            plan.apply(donor.image());
            return donor;
        } catch (IOException | JsonParseException e) {
            LOG.warn("Could not recolour {}", ID, e);
            return TextureContents.createMissing();
        }
    }

    private record Plan(Identifier source, double meanHue, double drift, List<Wave> waves) {
        private static final Codec<Wave> WAVE = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Wave::x),
                Codec.INT.fieldOf("y").forGetter(Wave::y),
                Codec.DOUBLE.fieldOf("weight").forGetter(Wave::weight),
                Codec.DOUBLE.fieldOf("phase").forGetter(Wave::phase)
        ).apply(i, Wave::new));

        private static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("source").forGetter(Plan::source),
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
            int[] px = image.getPixels();
            Recolour.turnHue(px, image.getWidth(), meanHue, drift, waves);
            int width = image.getWidth();
            for (int i = 0; i < px.length; i++) image.setPixel(i % width, i / width, px[i]);
        }
    }
}
