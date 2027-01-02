package com.immortalpath;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * How dangerous each enemy is. Every one belongs to a realm: meet it from below and its blows grow heavier
 * while yours barely mark it, so only clean rolls and parries will carry you through.
 */
public class Threat {
    public enum Rank { COMMON, MINI_BOSS, BOSS }

    public record Entry(RealmTier realm, Rank rank, double health, double damage) {}

    private static final ResourceLocation TOUGH = ResourceLocation.fromNamespaceAndPath(ImmortalPath.MODID, "threat");
    private static final Map<String, Entry> TABLE = new HashMap<>();

    static {
        common(RealmTier.PINNACLE, "hungry_maw_beast", "marrow_centipede", "cruel_villager", "insane_wanderer");
        common(RealmTier.QI_CONDENSATION, "chasm_tentacle", "bizarre_ascetic", "skin_stalker", "disguised_cultist", "ocular_warden");
        common(RealmTier.MORTAL, "cutthroat", "bandit_archer", "cinder_boar", "mire_widow", "gale_wolf");
        // the shadow is measured from its owner when it rises, so no realm stands between them
        TABLE.put("heart_mirror", new Entry(RealmTier.MORTAL, Rank.MINI_BOSS, 1, 1));
        common(RealmTier.THREE_FLOWERS, "bandit_brute", "sect_disciple", "stone_tortoise", "venom_adept", "corpse_puppet");
        common(RealmTier.FIVE_ENERGIES, "frost_disciple", "iron_disciple", "thunder_hawk", "blood_cultivator", "crag_ape");
        TABLE.put("bandit_chieftain", new Entry(RealmTier.THREE_FLOWERS, Rank.MINI_BOSS, 2, 1.5));
        TABLE.put("sect_master", new Entry(RealmTier.THREE_FLOWERS, Rank.BOSS, 2.5, 1.3));
        TABLE.put("frost_elder", new Entry(RealmTier.FIVE_ENERGIES, Rank.BOSS, 3, 1.5));
        TABLE.put("iron_elder", new Entry(RealmTier.PINNACLE, Rank.BOSS, 2.5, 1.4));
        common(RealmTier.THREE_FLOWERS, "loom_disciple");
        common(RealmTier.FIVE_ENERGIES, "thunder_disciple", "lantern_disciple");
        TABLE.put("loom_elder", new Entry(RealmTier.FIVE_ENERGIES, Rank.BOSS, 2.6, 1.4));
        TABLE.put("lantern_elder", new Entry(RealmTier.FIVE_ENERGIES, Rank.BOSS, 2.8, 1.5));
        common(RealmTier.FIVE_ENERGIES, "ghost_disciple");
        common(RealmTier.QI_CONDENSATION, "void_scout", "void_leech", "void_manta", "void_watcher");
        TABLE.put("ghost_elder", new Entry(RealmTier.PINNACLE, Rank.BOSS, 2.6, 1.4));
        TABLE.put("thunder_elder", new Entry(RealmTier.PINNACLE, Rank.BOSS, 2.6, 1.4));
        // the gate's guard stands a realm above anyone who can reach him
        TABLE.put("suruhtra", new Entry(RealmTier.QI_CONDENSATION, Rank.BOSS, 2.4, 1.25));
        TABLE.put("qing_xu", new Entry(RealmTier.NIRVANA_SHATTERER, Rank.BOSS, 1, 1));
        for (String beast : new String[]{"jade_python", "thunderbird", "stoneback_tyrant"}) {
            TABLE.put(beast, new Entry(RealmTier.QI_CONDENSATION, Rank.MINI_BOSS, 1.3, 1.15));
        }
    }

    private static void common(RealmTier realm, String... names) {
        for (String name : names) TABLE.put(name, new Entry(realm, Rank.COMMON, 1.8, 1.8));
    }

    @Nullable
    public static Entry of(@Nullable Entity entity) {
        if (entity == null) return null;
        if (entity instanceof StarGraveEntities.Devourer)
            return new Entry(RealmTier.NIRVANA_SHATTERER,Rank.MINI_BOSS,1,1);
        if (entity instanceof PaleLotusEntities.Spirit spirit) return switch(spirit.kind) {
            case REMNANT, WRAITH, SENTINEL -> new Entry(RealmTier.ASCENDANT,Rank.COMMON,1,1);
            case LEVIATHAN, PUPPET -> new Entry(RealmTier.NIRVANA_SHATTERER,Rank.MINI_BOSS,1,1);
            case SOVEREIGN -> new Entry(RealmTier.SPIRIT_VOID,Rank.BOSS,1,1);
            case ECHO -> new Entry(RealmTier.CORE_FORMATION,Rank.COMMON,1,1);
            default -> null;
        };
        if (entity instanceof MuspelheimEntities.Fireborn kin) return kin.threat();
        if (entity instanceof BeastStarEntities.Beast beast) return beast.threat();
        if (entity instanceof BrightColdFolk folk) return folk.threat();
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id.getNamespace().equals(ImmortalPath.MODID) ? TABLE.get(id.getPath()) : null;
    }

    /** How many realms the enemy stands above the player; never negative. */
    private static int gap(Entry entry, Player player) {
        return Math.max(0, entry.realm.ordinal() - Cultivation.of(player).rank());
    }

    public static float taken(Entry entry, Player player) {
        return 1 + 0.5f * gap(entry, player);
    }

    public static float dealt(Entry entry, Player player) {
        // nine realms' distance would leave nothing at all: against the Sealed Celestial, skill still has to count
        return (float) Math.max(entry.realm == RealmTier.NIRVANA_SHATTERER ? 0.45 : 0, Math.pow(0.65, gap(entry, player)));
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) return;
        Entry entry = of(mob);
        if (entry == null) return;
        boolean fresh = raise(mob, Attributes.MAX_HEALTH, entry.health);
        raise(mob, Attributes.ATTACK_DAMAGE, entry.damage);
        if (fresh) mob.setHealth(mob.getMaxHealth());
        Moves.adopt(mob, entry.rank);
    }

    private static boolean raise(Mob mob, Holder<Attribute> attribute, double times) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance == null || instance.hasModifier(TOUGH)) return false;
        instance.addPermanentModifier(new AttributeModifier(TOUGH, times - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        return true;
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Mob mob) Moves.forget(mob);
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide) Moves.tick(mob);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        Entity source = event.getSource().getEntity(), direct = event.getSource().getDirectEntity();
        // the severing finger takes a fixed amount, whatever the realms
        if (event.getEntity().level().isClientSide || event.getSource().is(AzureTiger.SEVERING)) return;
        Entry attacker = of(source);
        if (attacker != null && direct instanceof Mob mob && Moves.winding(mob)) {
            // an ordinary swing does not slip in while a great move is being shown
            event.setCanceled(true);
            return;
        }
        if (attacker != null && event.getEntity() instanceof Player player) {
            // arrows and the like take no strength from the archer's arm, so it is added here
            float missile = direct == source ? 1 : (float) attacker.damage;
            event.setAmount(event.getAmount() * missile * taken(attacker, player));
        }
        Entry defender = of(event.getEntity());
        if (defender != null && source instanceof Player player) {
            float opening = event.getEntity() instanceof Mob mob && Moves.staggered(mob) ? 1.5f : 1;
            event.setAmount(event.getAmount() * dealt(defender, player) * opening);
        }
    }
}
