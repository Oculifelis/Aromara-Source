package com.aromara.scent;

import com.aromara.data.AromaraTuning;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One step of a brazier or oil effect, read from JSON. Every number is either a literal or the name of an
 * {@link AromaraTuning} key, so a tuning pack keeps working on the shipped effects. Which fields matter depends on
 * {@code type}.
 */
public record Action(String type, Optional<String> entities, Optional<Val> radius, Optional<Val> amount, Optional<Val> seconds,
                     Optional<Val> chance, Optional<Val> tries, Optional<Val> pairs, Optional<Val> cost, Optional<Val> warpType,
                     Optional<ResourceLocation> block, Optional<ResourceLocation> effect, Optional<Val> amplifier, boolean rain) {

    /** A number from JSON: a literal, or the name of a tuning key. */
    public record Val(double literal, String key) {
        public static final Codec<Val> CODEC = Codec.either(Codec.DOUBLE, Codec.STRING).flatXmap(
                e -> e.map(d -> DataResult.success(new Val(d, null)),
                        s -> AromaraTuning.DEFAULTS.containsKey(s) ? DataResult.success(new Val(0, s)) : DataResult.<Val>error(() -> "unknown tuning key " + s)),
                v -> DataResult.success(v.key == null ? Either.<Double, String>left(v.literal) : Either.<Double, String>right(v.key)));

        public double get() {
            return key == null ? literal : AromaraTuning.get(key);
        }
    }

    public static final Codec<Action> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("type").forGetter(Action::type),
            Codec.STRING.optionalFieldOf("entities").forGetter(Action::entities),
            Val.CODEC.optionalFieldOf("radius").forGetter(Action::radius),
            Val.CODEC.optionalFieldOf("amount").forGetter(Action::amount),
            Val.CODEC.optionalFieldOf("seconds").forGetter(Action::seconds),
            Val.CODEC.optionalFieldOf("chance").forGetter(Action::chance),
            Val.CODEC.optionalFieldOf("tries").forGetter(Action::tries),
            Val.CODEC.optionalFieldOf("pairs").forGetter(Action::pairs),
            Val.CODEC.optionalFieldOf("cost").forGetter(Action::cost),
            Val.CODEC.optionalFieldOf("warp_type").forGetter(Action::warpType),
            ResourceLocation.CODEC.optionalFieldOf("block").forGetter(Action::block),
            ResourceLocation.CODEC.optionalFieldOf("effect").forGetter(Action::effect),
            Val.CODEC.optionalFieldOf("amplifier").forGetter(Action::amplifier),
            Codec.BOOL.optionalFieldOf("rain", false).forGetter(Action::rain)
    ).apply(i, Action::new));

    public static double num(Optional<Val> v, double fallback) {
        return v.map(Val::get).orElse(fallback);
    }
}
