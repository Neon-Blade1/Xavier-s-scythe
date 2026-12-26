package com.example;

import com.example.sculkcrossbow.SculkCrossbowListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

public final class SoulScythePlugin extends JavaPlugin implements Listener {
    private static final long SONIC_COOLDOWN_MS = 35_000L;
    private static final Set<Enchantment> ALLOWED_ENCHANTS = Set.of(
            Enchantment.SHARPNESS,
            Enchantment.SMITE,
            Enchantment.BANE_OF_ARTHROPODS,
            Enchantment.KNOCKBACK,
            Enchantment.LOOTING,
            Enchantment.FIRE_ASPECT,
            Enchantment.SWEEPING_EDGE,
            Enchantment.UNBREAKING,
            Enchantment.MENDING,
            Enchantment.VANISHING_CURSE
    );

    private NamespacedKey scytheKey, damageKey, speedKey, recipeKey, modelKey;
    private final Map<UUID, ItemDisplay> backDisplays = new HashMap<>();
    private final Map<UUID, Long> sonicCooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        scytheKey = new NamespacedKey(this, "xaviers_scythe");
        damageKey = new NamespacedKey(this, "attack_damage");
        speedKey = new NamespacedKey(this, "attack_speed");
        recipeKey = new NamespacedKey(this, "xaviers_scythe_recipe");
        modelKey = new NamespacedKey("soulscythe", "xaviers_scythe");
        ShapedRecipe r = new ShapedRecipe(recipeKey, createScythe()).shape("III", "RS/", "  /");
        r.setIngredient('I', Material.IRON_INGOT);
        r.setIngredient('R', Material.REDSTONE);
        r.setIngredient('S', Material.STRING);
        r.setIngredient('/', Material.STICK);
        Bukkit.addRecipe(r);
        Bukkit.getPluginManager().registerEvents(this, this);

        SculkCrossbowListener crossbow = new SculkCrossbowListener(this);
        Bukkit.getPluginManager().registerEvents(crossbow, this);
        if (getCommand("givesculkcrossbow") != null) {
            getCommand("givesculkcrossbow").setExecutor(crossbow);
        }

        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    tickBuffs(p);
                    syncBack(p);
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    @Override
    public void onDisable() {
        backDisplays.values().forEach(d -> { if (d.isValid()) d.remove(); });
        backDisplays.clear();
    }

    public ItemStack createScythe() {
        ItemStack s = new ItemStack(Material.IRON_HOE);
        ItemMeta m = s.getItemMeta();
        m.displayName(Component.text("Xavier's Scythe", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        m.lore(List.of(Component.text("Throw: 2.0-block sweep, pulls & burns, heals 1 heart on kill | Held: Regen, Resistance & Strength", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false)));
        m.setMaxStackSize(1);
        m.setItemModel(modelKey);
        if (m instanceof Damageable d) d.setMaxDamage(2031);
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(damageKey, 10.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(speedKey, -2.7, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        m.getPersistentDataContainer().set(scytheKey, PersistentDataType.BYTE, (byte) 1);
        s.setItemMeta(m);
        return s;
    }

    private boolean isScythe(ItemStack s) {
        return s != null && !s.getType().isAir() && s.hasItemMeta() && s.getItemMeta().getPersistentDataContainer().has(scytheKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        AnvilInventory inv = e.getInventory();
        ItemStack first = inv.getFirstItem();
        ItemStack second = inv.getSecondItem();
        if (!isScythe(first) || second == null || second.getType().isAir()) return;

        Map<Enchantment, Integer> incoming = second.getItemMeta() instanceof EnchantmentStorageMeta book
                ? book.getStoredEnchants()
                : second.getEnchantments();
        if (incoming.isEmpty()) return;

        ItemStack out = first.clone();
        boolean changed = false;
        int cost = 0;

        for (Map.Entry<Enchantment, Integer> entry : incoming.entrySet()) {
            Enchantment ench = entry.getKey();
            if (!ALLOWED_ENCHANTS.contains(ench)) continue;

            int cur = out.getEnchantmentLevel(ench);
            int add = entry.getValue();
            int next = (cur == add) ? Math.min(cur + 1, ench.getMaxLevel()) : Math.max(cur, add);
            if (next > cur) {
                out.addUnsafeEnchantment(ench, next);
                cost += Math.max(1, next);
                changed = true;
            }
        }

        if (changed) {
            e.setResult(out);
            e.getView().setRepairCost(Math.max(1, cost));
        }
    }

    private void tickBuffs(Player p) {
        PlayerInventory inv = p.getInventory();
        if (!isScythe(inv.getItemInMainHand()) && !isScythe(inv.getItemInOffHand())) return;
        for (PotionEffectType t : List.of(PotionEffectType.REGENERATION, PotionEffectType.RESISTANCE, PotionEffectType.STRENGTH)) {
            PotionEffect cur = p.getPotionEffect(t);
            if (cur == null || cur.getDuration() <= 55) p.addPotionEffect(new PotionEffect(t, 100, 0, true, false, true));
        }
    }

    private void syncBack(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack found = null;
        if (!isScythe(inv.getItemInMainHand()) && !isScythe(inv.getItemInOffHand())) {
            for (int i = 0; i < 36; i++) if (isScythe(inv.getItem(i))) { found = inv.getItem(i); break; }
        }
        ItemDisplay d = backDisplays.get(p.getUniqueId());
        if (found == null || p.isDead()) {
            if (d != null) { d.remove(); backDisplays.remove(p.getUniqueId()); }
            return;
        }
        if (d == null || !d.isValid()) {
            ItemStack item = found.clone();
            d = p.getWorld().spawn(p.getLocation(), ItemDisplay.class, e -> {
                e.setItemStack(item);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                e.setBillboard(Display.Billboard.FIXED);
                e.setPersistent(false);
                e.setTransformation(new Transformation(new Vector3f(-0.12F, -0.55F, -0.22F), new AxisAngle4f((float) Math.toRadians(-110.48), 1, 0, 0), new Vector3f(1.35F), new AxisAngle4f((float) Math.toRadians(179.97), 0, 0, 1)));
            });
            p.addPassenger(d);
            backDisplays.put(p.getUniqueId(), d);
        }
        d.setRotation(p.getBodyYaw(), 0F);
    }

    private void stunUndead(LivingEntity t) {
        if (!t.isDead() && Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(t.getType())) {
            t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 6, false, true, true));
            t.setVelocity(new Vector(0, t.getVelocity().getY(), 0));
        }
    }

    private void triggerSonicBoom(Player p) {
        long now = System.currentTimeMillis();
        long readyAt = sonicCooldowns.getOrDefault(p.getUniqueId(), 0L);
        if (now < readyAt) {
            long secsLeft = (readyAt - now + 999L) / 1000L;
            p.sendActionBar(Component.text("Sonic Boom recharging: " + secsLeft + "s", NamedTextColor.DARK_AQUA));
            return;
        }

        sonicCooldowns.put(p.getUniqueId(), now + SONIC_COOLDOWN_MS);
        World w = p.getWorld();
        Location chargeLoc = p.getLocation().add(0, 1.35, 0);
        w.playSound(chargeLoc, Sound.ENTITY_WARDEN_SONIC_CHARGE, 2.0F, 1.0F);
        w.spawnParticle(Particle.SCULK_CHARGE_POP, chargeLoc, 18, 0.35, 0.35, 0.35, 0.04);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) return;

                World world = p.getWorld();
                Location origin = p.getEyeLocation().subtract(0, 0.25, 0);
                Vector dir = origin.getDirection().normalize();
                world.playSound(origin, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0F, 1.0F);

                Set<UUID> hit = new HashSet<>();
                for (double dist = 1.5; dist <= 22.0; dist += 1.0) {
                    Location point = origin.clone().add(dir.clone().multiply(dist));
                    world.spawnParticle(Particle.SONIC_BOOM, point, 1, 0, 0, 0, 0);

                    for (Entity nearby : world.getNearbyEntities(point, 1.35, 1.35, 1.35)) {
                        if (!(nearby instanceof LivingEntity target)
