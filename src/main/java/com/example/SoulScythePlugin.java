package com.example;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.Damageable;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class SoulScythePlugin extends JavaPlugin implements Listener {
    private static final int COOLDOWN_TICKS = 100;
    private static final int UNDEAD_STUN_TICKS = 30;
    private static final int HELD_BUFF_TICKS = 100;
    private static final int HELD_BUFF_REFRESH_AT = 55;
    private static final int OUTBOUND_TICKS = 14;
    private static final int MAX_FLIGHT_TICKS = 60;
    private static final int MAX_DURABILITY = 2031;
    private static final double THROWN_DAMAGE = 6.0D;
    private static final int BURN_TICKS = 60;
    private static final double KILL_HEAL_AMOUNT = 2.0D;

    private NamespacedKey scytheKey;
    private NamespacedKey damageKey;
    private NamespacedKey speedKey;
    private NamespacedKey recipeKey;
    private NamespacedKey modelKey;

    private final Map<UUID, ItemDisplay> backDisplays = new HashMap<>();

    @Override
    public void onEnable() {
        this.scytheKey = new NamespacedKey(this, "xaviers_scythe");
        this.damageKey = new NamespacedKey(this, "attack_damage");
        this.speedKey = new NamespacedKey(this, "attack_speed");
        this.recipeKey = new NamespacedKey(this, "xaviers_scythe_recipe");
        this.modelKey = new NamespacedKey("soulscythe", "xaviers_scythe");

        registerRecipe();
        Bukkit.getPluginManager().registerEvents(this, this);

        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    tickHeldBuffs(player);
                    updateBackSheath(player);
                }
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    @Override
    public void onDisable() {
        for (ItemDisplay display : backDisplays.values()) {
            if (display.isValid()) {
                display.remove();
            }
        }
        backDisplays.clear();
    }

    public ItemStack createScythe() {
        ItemStack stack = new ItemStack(Material.IRON_HOE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("Xavier's Scythe", NamedTextColor.WHITE)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text(
                        "Throw: 2.0-block sweep, pulls & burns, heals 1 heart on kill | Held: Regen, Resistance & Strength",
                        NamedTextColor.AQUA
                ).decoration(TextDecoration.ITALIC, false)
        ));
        meta.setMaxStackSize(1);
        meta.setItemModel(modelKey);
        if (meta instanceof Damageable damageable) {
            damageable.setMaxDamage(MAX_DURABILITY);
        }
        meta.addAttributeModifier(
                Attribute.ATTACK_DAMAGE,
                new AttributeModifier(damageKey, 10.0D, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
        );
        meta.addAttributeModifier(
                Attribute.ATTACK_SPEED,
                new AttributeModifier(speedKey, -2.7D, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
        );
        meta.getPersistentDataContainer().set(scytheKey, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    private boolean isScythe(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer().has(scytheKey, PersistentDataType.BYTE);
    }

    private void registerRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createScythe());
        recipe.shape("III", "RS/", "  /");
        recipe.setIngredient('I', Material.IRON_INGOT);
        recipe.setIngredient('R', Material.REDSTONE);
        recipe.setIngredient('S', Material.STRING);
        recipe.setIngredient('/', Material.STICK);
        Bukkit.addRecipe(recipe);
    }

    private void refreshHeldBuff(Player player, PotionEffectType type) {
        PotionEffect current = player.getPotionEffect(type);
        if (current == null || current.getDuration() <= HELD_BUFF_REFRESH_AT) {
            player.addPotionEffect(new PotionEffect(type, HELD_BUFF_TICKS, 0, true, false, true));
        }
    }

    private void tickHeldBuffs(Player player) {
        PlayerInventory inv = player.getInventory();
        if (isScythe(inv.getItemInMainHand()) || isScythe(inv.getItemInOffHand())) {
            refreshHeldBuff(player, PotionEffectType.REGENERATION);
            refreshHeldBuff(player, PotionEffectType.RESISTANCE);
            refreshHeldBuff(player, PotionEffectType.STRENGTH);
        }
    }

    private ItemStack findSheathedScythe(Player player) {
        PlayerInventory inv = player.getInventory();
        if (isScythe(inv.getItemInMainHand()) || isScythe(inv.getItemInOffHand())) {
            return null;
        }
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inv.getItem(slot);
            if (isScythe(item)) {
                return item;
            }
        }
        return null;
    }

    private void updateBackSheath(Player player) {
        ItemStack sheathed = findSheathedScythe(player);
        ItemDisplay existing = backDisplays.get(player.getUniqueId());
        if (sheathed == null || player.isDead()) {
            if (existing != null) {
                existing.remove();
                backDisplays.remove(player.getUniqueId());
            }
            return;
        }

        if (existing == null || !existing.isValid()) {
            ItemDisplay display = player.getWorld().spawn(player.getLocation(), ItemDisplay.class, spawned -> {
                spawned.setItemStack(sheathed.clone());
                spawned.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                spawned.setBillboard(Display.Billboard.FIXED);
                spawned.setPersistent(false);
                spawned.setTransformation(new Transformation(
                        new Vector3f(-0.12F, -0.55F, -0.22F),
                        new AxisAngle4f((float) Math.toRadians(-110.48F), 1.0F, 0.0F, 0.0F),
                        new Vector3f(1.35F, 1.35F, 1.35F),
                        new AxisAngle4f((float) Math.toRadians(179.97F), 0.0F, 0.0F, 1.0F)
                ));
            });
            player.addPassenger(display);
            backDisplays.put(player.getUniqueId(), display);
            existing = display;
        }
        existing.setRotation(player.getBodyYaw(), 0.0F);
    }

    private void applyUndeadStun(LivingEntity target) {
        if (!target.isDead() && Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(target.getType())) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, UNDEAD_STUN_TICKS, 6, false, true, true));
            Vector v = target.getVelocity();
            target.setVelocity(new Vector(0.0D, v.getY(), 0.0D));
        }
    }

    private ItemStack damageOneDurability(ItemStack stack) {
        ItemStack copy = stack.clone();
        if (copy.getItemMeta() instanceof Damageable damageable) {
            int nextDamage = damageable.getDamage() + 1;
            int max = damageable.hasMaxDamage() ? damageable.getMaxDamage() : MAX_DURABILITY;
            if (nextDamage >= max) {
                return null;
            }
            damageable.setDamage(nextDamage);
            copy.setItemMeta(damageable);
        }
        return copy;
    }

    @EventHandler
    public void onMeleeHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)
                || !(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!isScythe(player.getInventory().getItemInMainHand())) {
            return;
        }
        boolean isCrit = player.getFallDistance() > 0.0F
                && !player.isOnGround()
                && !player.isClimbing()
                && !player.isInWater()
                && !player.isInsideVehicle()
                && !player.isSprinting();
        if (isCrit) {
            event.setDamage(event.getDamage() + 1.5D);
        }
